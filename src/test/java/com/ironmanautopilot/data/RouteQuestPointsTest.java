package com.ironmanautopilot.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.state.AccountState;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class RouteQuestPointsTest {
    // https://oldschool.runescape.wiki/w/Quests/List aggregates the nine 1-QP RFD stages and the final fight.
    private static final Map<Quest, Integer> QUEST_POINT_REWARDS = Map.ofEntries(
        Map.entry(Quest.ALFRED_GRIMHANDS_BARCRAWL, 0),
        Map.entry(Quest.ANIMAL_MAGNETISM, 1),
        Map.entry(Quest.A_SOULS_BANE, 1),
        Map.entry(Quest.BELOW_ICE_MOUNTAIN, 1),
        Map.entry(Quest.BIG_CHOMPY_BIRD_HUNTING, 2),
        Map.entry(Quest.BIOHAZARD, 3),
        Map.entry(Quest.BLACK_KNIGHTS_FORTRESS, 3),
        Map.entry(Quest.BONE_VOYAGE, 1),
        Map.entry(Quest.CABIN_FEVER, 2),
        Map.entry(Quest.CHILDREN_OF_THE_SUN, 1),
        Map.entry(Quest.CLIENT_OF_KOUREND, 1),
        Map.entry(Quest.CLOCK_TOWER, 1),
        Map.entry(Quest.COOKS_ASSISTANT, 1),
        Map.entry(Quest.CREATURE_OF_FENKENSTRAIN, 2),
        Map.entry(Quest.DADDYS_HOME, 0),
        Map.entry(Quest.DARKNESS_OF_HALLOWVALE, 2),
        Map.entry(Quest.DEATH_PLATEAU, 1),
        Map.entry(Quest.DEFENDER_OF_VARROCK, 2),
        Map.entry(Quest.DEMON_SLAYER, 3),
        Map.entry(Quest.DESERT_TREASURE_I, 3),
        Map.entry(Quest.DRAGON_SLAYER_I, 2),
        Map.entry(Quest.DRUIDIC_RITUAL, 4),
        Map.entry(Quest.DWARF_CANNON, 1),
        Map.entry(Quest.ENLIGHTENED_JOURNEY, 1),
        Map.entry(Quest.ENTER_THE_ABYSS, 0),
        Map.entry(Quest.ERNEST_THE_CHICKEN, 4),
        Map.entry(Quest.FAIRYTALE_I__GROWING_PAINS, 2),
        Map.entry(Quest.FAMILY_CREST, 1),
        Map.entry(Quest.FIGHT_ARENA, 2),
        Map.entry(Quest.FISHING_CONTEST, 1),
        Map.entry(Quest.GARDEN_OF_TRANQUILLITY, 2),
        Map.entry(Quest.GERTRUDES_CAT, 1),
        Map.entry(Quest.GHOSTS_AHOY, 2),
        Map.entry(Quest.GOBLIN_DIPLOMACY, 5),
        Map.entry(Quest.HEROES_QUEST, 1),
        Map.entry(Quest.HOLY_GRAIL, 2),
        Map.entry(Quest.HORROR_FROM_THE_DEEP, 2),
        Map.entry(Quest.ICTHLARINS_LITTLE_HELPER, 2),
        Map.entry(Quest.IMP_CATCHER, 1),
        Map.entry(Quest.IN_AID_OF_THE_MYREQUE, 2),
        Map.entry(Quest.IN_SEARCH_OF_THE_MYREQUE, 2),
        Map.entry(Quest.JUNGLE_POTION, 1),
        Map.entry(Quest.KINGS_RANSOM, 1),
        Map.entry(Quest.LEGENDS_QUEST, 4),
        Map.entry(Quest.LOST_CITY, 3),
        Map.entry(Quest.MAGE_ARENA_I, 0),
        Map.entry(Quest.MERLINS_CRYSTAL, 6),
        Map.entry(Quest.MISTHALIN_MYSTERY, 1),
        Map.entry(Quest.MONKEY_MADNESS_I, 3),
        Map.entry(Quest.MONKS_FRIEND, 1),
        Map.entry(Quest.MURDER_MYSTERY, 3),
        Map.entry(Quest.NATURE_SPIRIT, 2),
        Map.entry(Quest.OBSERVATORY_QUEST, 2),
        Map.entry(Quest.ONE_SMALL_FAVOUR, 2),
        Map.entry(Quest.PERILOUS_MOONS, 2),
        Map.entry(Quest.PIRATES_TREASURE, 2),
        Map.entry(Quest.PLAGUE_CITY, 1),
        Map.entry(Quest.PRIEST_IN_PERIL, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__ANOTHER_COOKS_QUEST, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__EVIL_DAVE, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__KING_AWOWOGEI, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__LUMBRIDGE_GUIDE, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__MOUNTAIN_DWARF, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__PIRATE_PETE, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__SIR_AMIK_VARZE, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__SKRACH_UGLOGWEE, 1),
        Map.entry(Quest.RECIPE_FOR_DISASTER__WARTFACE__BENTNOZE, 1),
        Map.entry(Quest.ROMEO__JULIET, 5),
        Map.entry(Quest.ROYAL_TROUBLE, 1),
        Map.entry(Quest.RUM_DEAL, 2),
        Map.entry(Quest.RUNE_MYSTERIES, 1),
        Map.entry(Quest.SEA_SLUG, 1),
        Map.entry(Quest.SHADOW_OF_THE_STORM, 1),
        Map.entry(Quest.SHEEP_SHEARER, 1),
        Map.entry(Quest.SHIELD_OF_ARRAV, 1),
        Map.entry(Quest.SHILO_VILLAGE, 2),
        Map.entry(Quest.SWAN_SONG, 2),
        Map.entry(Quest.TEMPLE_OF_IKOV, 1),
        Map.entry(Quest.TEMPLE_OF_THE_EYE, 1),
        Map.entry(Quest.THE_CORSAIR_CURSE, 2),
        Map.entry(Quest.THE_DEPTHS_OF_DESPAIR, 1),
        Map.entry(Quest.THE_DIG_SITE, 2),
        Map.entry(Quest.THE_EYES_OF_GLOUPHRIE, 2),
        Map.entry(Quest.THE_FEUD, 1),
        Map.entry(Quest.THE_FREMENNIK_ISLES, 1),
        Map.entry(Quest.THE_FREMENNIK_TRIALS, 3),
        Map.entry(Quest.THE_GOLEM, 1),
        Map.entry(Quest.THE_GRAND_TREE, 5),
        Map.entry(Quest.THE_PATH_OF_GLOUPHRIE, 2),
        Map.entry(Quest.THE_QUEEN_OF_THIEVES, 1),
        Map.entry(Quest.THE_RESTLESS_GHOST, 1),
        Map.entry(Quest.THE_TOURIST_TRAP, 2),
        Map.entry(Quest.THRONE_OF_MISCELLANIA, 1),
        Map.entry(Quest.TREE_GNOME_VILLAGE, 2),
        Map.entry(Quest.TRIBAL_TOTEM, 1),
        Map.entry(Quest.TROLL_ROMANCE, 2),
        Map.entry(Quest.TROLL_STRONGHOLD, 1),
        Map.entry(Quest.TWILIGHTS_PROMISE, 1),
        Map.entry(Quest.UNDERGROUND_PASS, 5),
        Map.entry(Quest.WATERFALL_QUEST, 1),
        Map.entry(Quest.WHAT_LIES_BELOW, 1),
        Map.entry(Quest.WITCHS_HOUSE, 4),
        Map.entry(Quest.WITCHS_POTION, 1),
        Map.entry(Quest.X_MARKS_THE_SPOT, 1),
        Map.entry(Quest.ZOGRE_FLESH_EATERS, 1));

    @ParameterizedTest(name = "{0} requires {1} quest points")
    @CsvSource({"quest_legends, 107", "quest_recipe_for_disaster, 175"})
    void bundledRoute_questPointGate_hasEnoughPointsFromEarlierFullQuestSteps(String taskId, int requiredPoints) {
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());
        RouteDefinition route = catalog.findRoute("bruhsailer").orElseThrow();
        List<String> earlierTasks = route.getOrderedTaskIds().subList(0, route.getOrderedTaskIds().indexOf(taskId));
        List<Integer> gates = GuideRequirements.flatten(catalog.getTask(taskId).getPrerequisites()).stream()
            .filter(VarpRequirement.class::isInstance)
            .map(VarpRequirement.class::cast)
            .filter(requirement -> requirement.getVarpId() == VarPlayerID.QP)
            .map(VarpRequirement::getMinValue)
            .collect(Collectors.toList());

        int available = earlierTasks.stream().map(catalog::getTask).flatMap(task -> task.getSteps().stream())
            .filter(step -> step.getType() == StepType.DO_QUEST && GuideRepositoryTest.questStateAfter(step) == QuestState.FINISHED)
            .map(step -> step.getQuest().orElseThrow())
            .distinct()
            .mapToInt(quest -> {
                assertTrue(QUEST_POINT_REWARDS.containsKey(quest), () -> "Missing quest-point reward for " + quest);
                return QUEST_POINT_REWARDS.get(quest);
            })
            .sum();

        assertEquals(List.of(requiredPoints), gates, taskId + " readiness gate");
        assertTrue(available >= requiredPoints, () -> taskId + " needs " + requiredPoints + " QP but the route supplies " + available);
    }

    @ParameterizedTest
    @CsvSource({"174, false", "175, true"})
    void bundledRoute_culinaromancer_requires175PointsForBothReadinessAndStep(int questPoints, boolean ready) {
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());
        TaskDefinition task = catalog.getTask("quest_recipe_for_disaster");
        Requirement stepGate = task.getSteps().get(0).getCompletion().orElseThrow();
        RequirementEvaluator evaluator = new RequirementEvaluator(catalog);
        AccountState state = AccountState.builder()
            .manualCompletedTaskIds(Set.of("quest_rfd_late_subquests"))
            .questStates(Map.of(Quest.DESERT_TREASURE_I, QuestState.FINISHED))
            .varps(Map.of(VarPlayerID.QP, questPoints))
            .build();

        assertEquals(ready, evaluator.isSatisfied(task.getPrerequisites(), state), "task gate");
        assertEquals(ready, evaluator.isSatisfied(stepGate, state), "step gate");
    }

    @Test
    void bundledRoute_dragonSlayerTwo_hasMandatory200PointPrerequisite() {
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());
        Requirement prerequisites = catalog.getTask("quest_dragon_slayer_ii").getPrerequisites();
        List<Integer> questPointGates = prerequisites.getConditions().stream()
            .filter(VarpRequirement.class::isInstance)
            .map(VarpRequirement.class::cast)
            .filter(requirement -> requirement.getVarpId() == VarPlayerID.QP)
            .map(VarpRequirement::getMinValue)
            .collect(Collectors.toList());

        assertEquals(RequirementType.ALL_OF, prerequisites.getType());
        assertEquals(List.of(200), questPointGates);
    }
}
