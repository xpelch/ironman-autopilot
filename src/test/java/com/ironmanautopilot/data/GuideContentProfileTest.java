package com.ironmanautopilot.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.ScoredSuggestion;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.engine.SuggestionFilter;
import com.ironmanautopilot.engine.SuggestionReadiness;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class GuideContentProfileTest {
    private static final String ROUTE_ID = "bruhsailer";
    private static final Set<String> CHAPTER_ONE = Set.of("ch1-1", "ch1-2", "ch1-3", "ch1-4");
    private static final int FAIRY_RING_UNLOCK_PROGRESS = 40;
    private static final int KNIGHT_WAVES_COMPLETED = 8;

    private final GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());
    private final RouteDefinition route = catalog.findRoute(ROUTE_ID).orElseThrow();
    private final RequirementEvaluator evaluator = new RequirementEvaluator(catalog);
    private final AutopilotEngine autopilot = new AutopilotEngine(catalog, evaluator);
    private final SuggestionEngine suggestions = new SuggestionEngine(catalog, evaluator);

    @Test
    void evaluate_freshLevelThreeIronman_startsAtTheLumbridgeCook() {
        AccountState account = AccountState.builder().skillLevels(Map.of(Skill.HITPOINTS, 10)).build();

        AutopilotSnapshot snapshot = evaluate(account);

        assertEquals(0, snapshot.getCompletedCount());
        assertEquals("quest_cooks_assistant", snapshot.getActiveTask().orElseThrow().getId());
        assertEquals(Optional.of(Quest.COOKS_ASSISTANT), snapshot.getActiveStep().orElseThrow().getQuest());
        assertReadySuggestion(account, "suggest_shrimp");
        assertFalse(readySuggestions(account).stream().anyMatch(suggestion ->
            suggestion.getTask().getId().equals("suggest_giant_seaweed")));
    }

    @Test
    void evaluate_earlyGameSectionComplete_startsTheFremennikTrials() {
        AccountState account = AccountState.builder()
            .questStates(finishedQuests(CHAPTER_ONE))
            .skillLevels(Map.of(
                Skill.HITPOINTS, 54, Skill.AGILITY, 55, Skill.FIREMAKING, 85, Skill.FISHING, 58,
                Skill.THIEVING, 55, Skill.FARMING, 62, Skill.HUNTER, 39, Skill.MINING, 45, Skill.RANGED, 50,
                Skill.CRAFTING, 43))
            .varbits(earlyVarbits())
            .varps(minigameCompletions(90))
            .bankItems(earlyGear())
            .build();

        AutopilotSnapshot snapshot = evaluate(account);

        assertEquals(tasksIn(CHAPTER_ONE), snapshot.getCompletedCount());
        assertEquals("quest_fremennik_trials", snapshot.getActiveTask().orElseThrow().getId());
        assertReadySuggestion(account, "suggest_coal_bag");
        assertReadySuggestion(account, "suggest_tears_of_guthix");
    }

    @Test
    void evaluate_sotePrerequisitesComplete_selectsSongOfTheElves() {
        Set<String> finishedChapters = Set.of("ch1-1", "ch1-2", "ch1-3", "ch1-4", "ch2-1", "ch2-2");
        Map<Quest, QuestState> quests = finishedQuests(finishedChapters);
        List.of(Quest.LUNAR_DIPLOMACY, Quest.EADGARS_RUSE, Quest.DREAM_MENTOR, Quest.MY_ARMS_BIG_ADVENTURE,
            Quest.COLD_WAR, Quest.MAKING_FRIENDS_WITH_MY_ARM, Quest.REGICIDE, Quest.ROVING_ELVES, Quest.SHEEP_HERDER,
            Quest.MOURNINGS_END_PART_I, Quest.MOURNINGS_END_PART_II, Quest.MAKING_HISTORY)
            .forEach(quest -> quests.put(quest, QuestState.FINISHED));
        Map<Integer, Integer> bank = new HashMap<>(earlyGear());
        bank.put(ItemID.ZOMBIE_AXE, 1);
        bank.put(ItemID.WARPED_SCEPTRE, 1);
        AccountState account = AccountState.builder()
            .questStates(quests)
            .skillLevels(lateSkills())
            .bankItems(bank)
            .equipmentItems(Map.of(
                ItemID.HUNDRED_GAUNTLETS_LEVEL_10, 1,
                ItemID.INFERNAL_DEFENDER, 1,
                ItemID.BANDOS_CHESTPLATE, 1))
            .varps(minigameCompletions(214))
            .varbits(lateVarbits())
            .build();

        AutopilotSnapshot snapshot = evaluate(account);

        assertEquals("quest_song_of_the_elves", snapshot.getActiveTask().orElseThrow().getId());
        assertEquals(Optional.of(Quest.SONG_OF_THE_ELVES), snapshot.getActiveStep().orElseThrow().getQuest());
        assertTrue(evaluator.forState(account).isSatisfied(snapshot.getActiveTask().orElseThrow().getPrerequisites()));
        assertReadySuggestion(account, "suggest_giant_seaweed");
        assertReadySuggestion(account, "suggest_black_mask");
    }

    @Test
    void isTaskCompleted_pietyInactiveAfterKnightWaves_staysUnlocked() {
        AccountState account = AccountState.builder()
            .questStates(Map.of(Quest.KINGS_RANSOM, QuestState.FINISHED))
            .skillLevels(Map.of(Skill.PRAYER, 70, Skill.DEFENCE, 70))
            .varbits(Map.of(VarbitID.KR_KNIGHTWAVES_STATE, KNIGHT_WAVES_COMPLETED, VarbitID.PRAYER_PIETY, 0))
            .build();

        assertTrue(evaluator.isTaskCompleted("unlock_piety", account));
    }

    @ParameterizedTest
    @CsvSource({
        "unlock_fire_cape, " + ItemID.INFERNAL_CAPE,
        "unlock_dragon_defender, " + ItemID.INFERNAL_DEFENDER_GHOMMAL_6,
        "unlock_bowfa, " + ItemID.BOW_OF_FAERDHINEN_INFINITE_ITHELL,
        "suggest_rune_pouch, " + ItemID.DIVINE_RUNE_POUCH,
        "unlock_avas_assembler, " + ItemID.DIZANAS_QUIVER_INFINITE,
        "unlock_quest_cape, " + ItemID.SKILLCAPE_QP_TRIMMED,
    })
    void isTaskCompleted_upgradedEquipment_countsForTheOriginalMilestone(String taskId, int itemId) {
        AccountState account = AccountState.builder().equipmentItems(Map.of(itemId, 1)).build();

        assertTrue(evaluator.isTaskCompleted(taskId, account), taskId);
    }

    private AutopilotSnapshot evaluate(AccountState account) {
        return autopilot.evaluate(AutopilotRequest.builder(ROUTE_ID, account).build());
    }

    private void assertReadySuggestion(AccountState account, String taskId) {
        assertTrue(readySuggestions(account).stream().anyMatch(suggestion ->
            taskId.equals(suggestion.getTask().getId())), () -> "Expected a ready suggestion for " + taskId);
    }

    private List<ScoredSuggestion> readySuggestions(AccountState account) {
        List<ScoredSuggestion> result = suggestions.suggest(account, SuggestionFilter.builder().activeRouteId(ROUTE_ID).build());
        assertTrue(result.stream().allMatch(suggestion -> suggestion.getReadiness() == SuggestionReadiness.READY_NOW));
        return result;
    }

    private Map<Quest, QuestState> finishedQuests(Set<String> chapterIds) {
        Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
        route.getChapters().stream()
            .filter(chapter -> chapterIds.contains(chapter.getId()))
            .map(ChapterDefinition::getTaskIds)
            .flatMap(List::stream)
            .map(catalog::getTask)
            .map(TaskDefinition::getSteps)
            .flatMap(List::stream)
            .map(StepDefinition::getQuest)
            .flatMap(Optional::stream)
            .forEach(quest -> quests.put(quest, QuestState.FINISHED));
        return quests;
    }

    private long tasksIn(Set<String> chapterIds) {
        return route.getChapters().stream().filter(chapter -> chapterIds.contains(chapter.getId()))
            .map(ChapterDefinition::getTaskIds).mapToLong(List::size).sum();
    }

    private static Map<Skill, Integer> lateSkills() {
        Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
        for (Skill skill : Skill.values()) {
            levels.put(skill, 72);
        }
        levels.put(Skill.FIREMAKING, 85);
        levels.put(Skill.MAGIC, 80);
        levels.put(Skill.SLAYER, 74);
        return levels;
    }

    private static Map<Integer, Integer> minigameCompletions(int questPoints) {
        return Map.of(VarPlayerID.QP, questPoints, VarPlayerID.TOTAL_TEMPOROSS_KILLS, 16, VarPlayerID.TOTAL_GOTR_KILLS, 23);
    }

    private static Map<Integer, Integer> earlyVarbits() {
        return Map.of(
            VarbitID.ARDOUGNE_EASY_REWARD, 1, VarbitID.FAIRY2_QUEENCURE_QUEST, FAIRY_RING_UNLOCK_PROGRESS,
            VarbitID.VARROCK_EASY_REWARD, 1, VarbitID.LUMBRIDGE_EASY_REWARD, 1, VarbitID.VARROCK_MEDIUM_REWARD, 1,
            VarbitID.KOUREND_EASY_REWARD, 1, VarbitID.ZEP_MULTI_GNO, 1);
    }

    private static Map<Integer, Integer> lateVarbits() {
        Map<Integer, Integer> varbits = new HashMap<>(earlyVarbits());
        varbits.putAll(Map.of(
            VarbitID.KR_KNIGHTWAVES_STATE, KNIGHT_WAVES_COMPLETED, VarbitID.MORYTANIA_HARD_REWARD, 1,
            VarbitID.VARROCK_HARD_REWARD, 1, VarbitID.LUMBRIDGE_HARD_REWARD, 1, VarbitID.KANDARIN_HARD_REWARD, 1,
            VarbitID.FALADOR_HARD_REWARD, 1));
        return varbits;
    }

    private static Map<Integer, Integer> earlyGear() {
        return Map.ofEntries(
            Map.entry(ItemID.GRACEFUL_HOOD, 1), Map.entry(ItemID.GRACEFUL_CAPE, 1),
            Map.entry(ItemID.GRACEFUL_TOP, 1), Map.entry(ItemID.GRACEFUL_LEGS, 1), Map.entry(ItemID.GRACEFUL_GLOVES, 1),
            Map.entry(ItemID.GRACEFUL_BOOTS, 1), Map.entry(ItemID.ROGUESDEN_HELM, 1), Map.entry(ItemID.ROGUESDEN_BODY, 1),
            Map.entry(ItemID.ROGUESDEN_LEGS, 1), Map.entry(ItemID.ROGUESDEN_GLOVES, 1), Map.entry(ItemID.ROGUESDEN_BOOTS, 1),
            Map.entry(ItemID.ANMA_50_REWARD, 1), Map.entry(ItemID.IBANSTAFF_UPGRADED, 1));
    }
}
