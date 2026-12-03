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
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.state.AccountState;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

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
            .questStates(questProgressAfter(CHAPTER_ONE))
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
        Map<Quest, QuestState> quests = questProgressAfter(finishedChapters);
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

    @ParameterizedTest(name = "{0}")
    @MethodSource("equipmentCompletionCases")
    void isTaskCompleted_equipmentVariants_matchExpectedMilestone(EquipmentCompletionCase completionCase) {
        AccountState account = AccountState.builder()
            .equipmentItems(Map.of(completionCase.itemId, 1))
            .questStates(completionCase.quests)
            .build();

        assertTrue(evaluator.isTaskCompleted(completionCase.taskId, account));
    }

    @Test
    void isTaskCompleted_unrelatedEquipment_doesNotCompleteBowfaMilestone() {
        AccountState account = AccountState.builder().equipmentItems(Map.of(ItemID.COINS, 1)).build();

        assertFalse(evaluator.isTaskCompleted("unlock_bowfa", account));
    }

    private static Stream<EquipmentCompletionCase> equipmentCompletionCases() {
        return Stream.of(
            equipment("unlock_fire_cape", ItemID.TZHAAR_CAPE_FIRE),
            equipment("unlock_fire_cape", ItemID.INFERNAL_CAPE),
            equipment("unlock_fire_cape", ItemID.SKILLCAPE_MAX_FIRECAPE),
            equipment("unlock_fire_cape", ItemID.SKILLCAPE_MAX_INFERNALCAPE_TROUVER_BROKEN),
            equipment("unlock_dragon_defender", ItemID.DRAGON_PARRYINGDAGGER),
            equipment("unlock_dragon_defender", ItemID.INFERNAL_DEFENDER_GHOMMAL_6),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INACTIVE),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_ITHELL),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_IORWERTH),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_TRAHAEARN),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_CADARN),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_CRWYS),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_MEILYR),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_AMLODD),
            equipment("unlock_bowfa", ItemID.BOW_OF_FAERDHINEN_INFINITE_DEADMAN),
            equipment("suggest_rune_pouch", ItemID.BH_RUNE_POUCH),
            equipment("suggest_rune_pouch", ItemID.DIVINE_RUNE_POUCH),
            equipment("unlock_avas_assembler", ItemID.DIZANAS_QUIVER_INFINITE),
            equipment("unlock_avas_assembler", ItemID.SKILLCAPE_MAX_ASSEMBLER),
            equipment("unlock_avas_assembler", ItemID.SKILLCAPE_MAX_ASSEMBLER_MASORI_TROUVER),
            equipment("unlock_avas_assembler", ItemID.SKILLCAPE_MAX_DIZANAS),
            equipmentWithQuest("quest_animal_magnetism", ItemID.SKILLCAPE_MAX_ANMA, Quest.ANIMAL_MAGNETISM),
            equipmentWithQuest("quest_animal_magnetism", ItemID.SKILLCAPE_MAX_DIZANAS, Quest.ANIMAL_MAGNETISM),
            equipmentWithQuest("quest_mage_arena_ii", ItemID.SKILLCAPE_MAX_SARADOMIN2_BROKEN, Quest.MAGE_ARENA_II),
            equipmentWithQuest("quest_mage_arena_ii", ItemID.SKILLCAPE_MAX_ZAROS, Quest.MAGE_ARENA_II),
            equipmentWithQuest("quest_underground_pass", ItemID.BROKENIBANSTAFF, Quest.UNDERGROUND_PASS),
            equipment("unlock_fighter_torso", ItemID.TORVA_CHEST_SANGUINE),
            equipment("unlock_fighter_torso", ItemID.TORVA_CHEST_LEGACY),
            equipment("suggest_black_mask", ItemID.SW_SLAYER_HELM_I),
            equipment("suggest_black_mask", ItemID.PVPA_SLAYER_HELM_I_ARAXYTE),
            equipment("suggest_shooting_stars", ItemID.CELESTIAL_SIGNET_CHARGED),
            equipment("suggest_barrows_tank_gear", ItemID.BARROWS_DHAROK_BODY_BROKEN),
            equipment("unlock_quest_cape", ItemID.SKILLCAPE_QP),
            equipment("unlock_quest_cape", ItemID.SKILLCAPE_QP_TRIMMED));
    }

    private static EquipmentCompletionCase equipment(String taskId, int itemId) {
        return new EquipmentCompletionCase(taskId, itemId, Map.of());
    }

    private static EquipmentCompletionCase equipmentWithQuest(String taskId, int itemId, Quest quest) {
        return new EquipmentCompletionCase(taskId, itemId, Map.of(quest, QuestState.FINISHED));
    }

    private static final class EquipmentCompletionCase {
        private final String taskId;
        private final int itemId;
        private final Map<Quest, QuestState> quests;

        private EquipmentCompletionCase(String taskId, int itemId, Map<Quest, QuestState> quests) {
            this.taskId = taskId;
            this.itemId = itemId;
            this.quests = Map.copyOf(quests);
        }

        @Override
        public String toString() {
            return taskId + ", item " + itemId;
        }
    }

    @ParameterizedTest
    @CsvSource({
        "unlock_zombie_axe, " + ItemID.ZOMBIE_AXE_BROKEN + ", " + ItemID.ZOMBIE_AXE,
        "unlock_warped_sceptre, " + ItemID.WARPED_SCEPTRE_UNCHARGED + ", " + ItemID.WARPED_SCEPTRE
    })
    void evaluate_repairableDrop_advancesToPreparationWithoutCompletingMilestone(
        String taskId, int droppedItem, int usableItem) {
        AccountState drop = AccountState.builder().inventoryItems(Map.of(droppedItem, 1)).build();
        AccountState usable = AccountState.builder().inventoryItems(Map.of(usableItem, 1)).build();

        AutopilotSnapshot snapshot = autopilot.evaluate(AutopilotRequest.builder(ROUTE_ID, drop)
            .focusedTaskId(taskId).build());

        assertEquals(taskId, snapshot.getActiveTask().orElseThrow().getId());
        assertEquals(1, snapshot.getActiveStepIndex(), taskId);
        assertFalse(evaluator.isTaskCompleted(taskId, drop));
        assertTrue(evaluator.isTaskCompleted(taskId, usable));
    }

    @ParameterizedTest
    @CsvSource({"0, 0, false", "182, 183, false", "183, 183, true"})
    void isSatisfied_questCapeReadiness_tracksCurrentQuestCountEvenWithBankedCape(
        int questsFinished, int totalQuests, boolean ready) {
        Map<Skill, Integer> skills = new EnumMap<>(Skill.class);
        for (Skill skill : Skill.values()) {
            skills.put(skill, 99);
        }
        AccountState state = AccountState.builder().bankItems(Map.of(ItemID.SKILLCAPE_QP_TRIMMED, 1))
            .questStates(Map.of(Quest.DEATH_TO_THE_DORGESHUUN, QuestState.FINISHED))
            .skillLevels(skills)
            .varbits(Map.of(VarbitID.QUESTS_COMPLETED_COUNT, questsFinished, VarbitID.QUESTS_TOTAL_COUNT,
                totalQuests, VarbitID.LUMBRIDGE_HARD_REWARD, 1))
            .build();

        assertTrue(evaluator.isTaskCompleted("unlock_quest_cape", state));
        assertEquals(ready, hasPrerequisites("unlock_quest_cape", state));
        assertEquals(ready, hasPrerequisites("diary_lumbridge_elite", state));
    }

    @ParameterizedTest
    @CsvSource({"182, 0", "183, 1"})
    void evaluate_focusedQuestCapeWithoutCape_advancesOnlyWhenEveryQuestIsFinished(
        int questsFinished, int expectedStep) {
        String taskId = "unlock_quest_cape";
        AccountState state = AccountState.builder()
            .varbits(Map.of(VarbitID.QUESTS_COMPLETED_COUNT, questsFinished, VarbitID.QUESTS_TOTAL_COUNT, 183))
            .build();

        AutopilotSnapshot snapshot = autopilot.evaluate(
            AutopilotRequest.builder(ROUTE_ID, state).focusedTaskId(taskId).build());

        assertEquals(taskId, snapshot.getActiveTask().orElseThrow().getId());
        assertEquals(expectedStep, snapshot.getActiveStepIndex());
    }

    @ParameterizedTest
    @CsvSource({"70, 59, false", "70, 60, true", "99, 1, true"})
    void isSatisfied_dragonDefenderGate_acceptsCombined130OrSingle99(int attack, int strength, boolean ready) {
        AccountState state = AccountState.builder()
            .skillLevels(Map.of(Skill.ATTACK, attack, Skill.STRENGTH, strength))
            .build();

        assertEquals(ready, hasPrerequisites("unlock_dragon_defender", state));
    }

    @ParameterizedTest
    @CsvSource({"72, false", "73, true"})
    void isSatisfied_dreamMentorGate_requires85Combat(int meleeLevel, boolean ready) {
        AccountState state = AccountState.builder()
            .questStates(Map.of(Quest.LUNAR_DIPLOMACY, QuestState.FINISHED, Quest.EADGARS_RUSE, QuestState.FINISHED))
            .skillLevels(Map.of(
                Skill.ATTACK, meleeLevel, Skill.STRENGTH, meleeLevel, Skill.DEFENCE, 60,
                Skill.HITPOINTS, 70, Skill.PRAYER, 43))
            .build();

        assertEquals(ready, hasPrerequisites("quest_dream_mentor", state));
    }

    @ParameterizedTest
    @CsvSource({"0, 0, false", "1, 0, true", "0, 1, true"})
    void isSatisfied_varrockMediumPendantPrep_needsUsableTeleportOrCompletedChecklist(
        int mounted, int diaryComplete, boolean prepared) {
        TaskDefinition task = catalog.getTask("diary_varrock_medium");
        Requirement prep = task.getSteps().get(3).getCompletion().orElseThrow();
        AccountState state = AccountState.builder()
            .varbits(Map.of(
                VarbitID.VM_NECKLACE, 1,
                VarbitID.POH_NEXUS_DIGSITE, mounted,
                VarbitID.VARROCK_DIARY_MEDIUM_COMPLETE, diaryComplete))
            .build();

        assertEquals(prepared, evaluator.isSatisfied(prep, state));
    }

    @Test
    void isSatisfied_varrockMediumPendantPrep_acceptsChargedPortablePendant() {
        TaskDefinition task = catalog.getTask("diary_varrock_medium");
        Requirement prep = task.getSteps().get(3).getCompletion().orElseThrow();
        AccountState state = AccountState.builder().inventoryItems(Map.of(ItemID.NECKLACE_OF_DIGSITE_1, 1)).build();

        assertTrue(evaluator.isSatisfied(prep, state));
    }

    @ParameterizedTest
    @CsvSource({
        ItemID.HAT_OF_THE_EYE_RED + ", " + ItemID.HAT_OF_THE_EYE_BLUE + ", false",
        ItemID.HAT_OF_THE_EYE_RED + ", " + ItemID.ROBE_TOP_OF_THE_EYE + ", true",
        ItemID.BOOTS_OF_THE_EYE + ", " + ItemID.ROBE_BOTTOM_OF_THE_EYE + ", true"
    })
    void isSatisfied_lumbridgeEliteWithMagicLantern_requiresTwoDistinctRaiments(
        int firstPiece, int secondPiece, boolean ready) {
        AccountState state = AccountState.builder()
            .skillLevels(Map.of(
                Skill.AGILITY, 70, Skill.RANGED, 70, Skill.SMITHING, 88, Skill.STRENGTH, 70,
                Skill.THIEVING, 78, Skill.WOODCUTTING, 75, Skill.RUNECRAFT, 57))
            .questStates(Map.of(Quest.DEATH_TO_THE_DORGESHUUN, QuestState.FINISHED))
            .varbits(Map.of(VarbitID.QUESTS_COMPLETED_COUNT, 183, VarbitID.QUESTS_TOTAL_COUNT, 183,
                VarbitID.LUMBRIDGE_HARD_REWARD, 1))
            .bankItems(Map.of(firstPiece, 1, secondPiece, 1, ItemID.ABYSSAL_LANTERN_MAGIC, 1, ItemID.SKILLCAPE_QP, 1))
            .build();

        assertEquals(ready, hasPrerequisites("diary_lumbridge_elite", state));
    }

    @ParameterizedTest
    @CsvSource({"41, 0, false", "42, 0, true", "41, 1, true"})
    void isSatisfied_piratePeteGate_requiresFishbowlAccessInEarlyRfd(int crafting, int fishbowls, boolean ready) {
        AccountState state = AccountState.builder()
            .questStates(Map.of(Quest.COOKS_ASSISTANT, QuestState.FINISHED, Quest.FISHING_CONTEST, QuestState.FINISHED))
            .skillLevels(Map.of(Skill.CRAFTING, crafting, Skill.COOKING, 31, Skill.FLETCHING, 5, Skill.RANGED, 30))
            .inventoryItems(fishbowls == 0 ? Map.of() : Map.of(ItemID.FISHBOWL_EMPTY, fishbowls))
            .build();

        assertEquals(ready, hasPrerequisites("quest_rfd_early_subquests", state));
    }

    @ParameterizedTest
    @CsvSource({"AFK, 2", "QUICK_WIN, 3"})
    void suggest_freshIronman_topReadySuggestionsFitShortSessions(TaskTag tag, int expectedCount) {
        AccountState fresh = AccountState.builder().skillLevels(Map.of(Skill.HITPOINTS, 10)).build();
        SuggestionFilter filter = SuggestionFilter.builder().requiredTags(Set.of(tag)).activeRouteId(ROUTE_ID)
            .maxResults(3).build();

        List<ScoredSuggestion> ranked = suggestions.suggest(fresh, filter);

        assertEquals(expectedCount, ranked.size());
        assertTrue(ranked.stream().allMatch(suggestion -> suggestion.getReadiness() == SuggestionReadiness.READY_NOW
            && suggestion.getTask().getEstimatedMinutes() <= 30));
        assertTrue(ranked.stream().anyMatch(suggestion -> suggestion.getTask().getId().startsWith("suggest_starter_")
            || suggestion.getTask().getId().equals("quest_cooks_assistant")));
        assertFalse(hasPrerequisites("slayer_85", fresh));
    }

    @ParameterizedTest
    @CsvSource({"0, true", "1, false"})
    void suggest_zaffStockReset_respectsLiveStateEvenWithLegacyMark(int claimed, boolean expected) {
        String taskId = "suggest_battlestaff_shop";
        AccountState state = AccountState.builder().inventoryItems(Map.of(ItemID.COINS, 105_000))
            .varbits(Map.of(VarbitID.VARROCK_EASY_REWARD, 1, VarbitID.ZAFF_LAST_CLAIMED, claimed))
            .manualCompletedTaskIds(Set.of(taskId))
            .build();

        assertEquals(expected, readySuggestions(state).stream()
            .anyMatch(suggestion -> suggestion.getTask().getId().equals(taskId)));
    }

    @ParameterizedTest
    @CsvSource({"1, 105000", "2, 210000", "3, 420000", "4, 840000"})
    void suggest_zaffStock_requiresCashForHighestClaimedTier(int highestTier, int price) {
        String taskId = "suggest_battlestaff_shop";
        Map<Integer, Integer> varbits = Map.of(
            VarbitID.VARROCK_EASY_REWARD, 1, VarbitID.VARROCK_MEDIUM_REWARD, highestTier >= 2 ? 1 : 0,
            VarbitID.VARROCK_HARD_REWARD, highestTier >= 3 ? 1 : 0, VarbitID.VARROCK_ELITE_REWARD, highestTier >= 4 ? 1 : 0);
        AccountState below = AccountState.builder().varbits(varbits).inventoryItems(Map.of(ItemID.COINS, price - 1)).build();
        AccountState exact = AccountState.builder().varbits(varbits).inventoryItems(Map.of(ItemID.COINS, price)).build();

        assertFalse(readySuggestions(below).stream().anyMatch(suggestion -> suggestion.getTask().getId().equals(taskId)));
        assertReadySuggestion(exact, taskId);
    }

    @ParameterizedTest
    @CsvSource({"126, 750000, true", "127, 749999, true", "127, 750000, false", "127, 750001, false"})
    void suggest_kingdomUpkeep_returnsWhenApprovalOrCoffersDrop(int approval, int coffers, boolean expected) {
        String taskId = "suggest_kingdom_upkeep";
        AccountState state = AccountState.builder()
            .questStates(Map.of(Quest.THRONE_OF_MISCELLANIA, QuestState.FINISHED))
            .varbits(Map.of(VarbitID.MISC_APPROVAL, approval, VarbitID.MISC_COFFERS, coffers))
            .manualCompletedTaskIds(Set.of(taskId))
            .build();

        assertEquals(expected, readySuggestions(state).stream()
            .anyMatch(suggestion -> suggestion.getTask().getId().equals(taskId)));
    }

    @Test
    void isTaskCompleted_mixedForestryAndLumberjackPieces_countAsASet() {
        AccountState state = AccountState.builder().equipmentItems(Map.of(
            ItemID.FORESTRY_LUMBERJACK_HAT, 1, ItemID.RAMBLE_LUMBERJACK_TOP, 1,
            ItemID.FORESTRY_LUMBERJACK_LEGS, 1, ItemID.RAMBLE_LUMBERJACK_BOOTS, 1)).build();

        assertTrue(evaluator.isTaskCompleted("suggest_lumberjack", state));
    }

    @Test
    void suggest_bankedRunePouchNote_doesNotRequireSlayerPoints() {
        AccountState state = AccountState.builder().bankItems(Map.of(ItemID.PROMISSORY_NOTE_RUNEPOUCH, 1)).build();

        assertReadySuggestion(state, "suggest_rune_pouch");
    }

    @ParameterizedTest
    @CsvSource({"94, false", "95, true"})
    void isTaskCompleted_karambwanStockpile_countsInventoryAndBankTogether(int banked, boolean completed) {
        AccountState state = AccountState.builder()
            .inventoryItems(Map.of(ItemID.TBWT_RAW_KARAMBWAN, 5))
            .bankItems(Map.of(ItemID.TBWT_RAW_KARAMBWAN, banked))
            .build();

        assertEquals(completed, evaluator.isTaskCompleted("suggest_karambwan", state));
    }

    @ParameterizedTest
    @CsvSource({"749, 30, false", "750, 29, false", "750, 30, true", "1499, 0, false", "1500, 0, true"})
    void isSatisfied_lmsEligibleWithoutSlayerPoints_canEarnRunePouch(int totalLevel, int questPoints, boolean ready) {
        Map<Skill, Integer> skills = new EnumMap<>(Skill.class);
        int skillCount = Skill.values().length;
        for (Skill skill : Skill.values()) {
            int remainderBonus = skill.ordinal() < totalLevel % skillCount ? 1 : 0;
            skills.put(skill, totalLevel / skillCount + remainderBonus);
        }
        AccountState state = AccountState.builder().skillLevels(skills).varps(Map.of(VarPlayerID.QP, questPoints)).build();

        assertEquals(ready, hasPrerequisites("suggest_rune_pouch", state));
    }

    @Test
    void evaluate_dragonSlayerTwo_opensPyreShipPrepBeforeTheDragonQuest() {
        AccountState state = AccountState.builder().questStates(Map.of(Quest.A_TAIL_OF_TWO_CATS, QuestState.FINISHED))
            .varbits(Map.of(VarbitID.BRUT_FIRE, 3)).build();

        AutopilotSnapshot snapshot = autopilot.evaluate(AutopilotRequest.builder(ROUTE_ID, state)
            .focusedTaskId("quest_dragon_slayer_ii").build());

        assertEquals(0, snapshot.getActiveStepIndex());
        assertEquals(List.of(Quest.A_TAIL_OF_TWO_CATS, Quest.DRAGON_SLAYER_II),
            snapshot.getActiveTask().orElseThrow().getSteps().stream().flatMap(step -> step.getQuest().stream())
                .collect(Collectors.toList()));
    }

    private boolean hasPrerequisites(String taskId, AccountState state) {
        return evaluator.isSatisfied(catalog.getTask(taskId).getPrerequisites(), state);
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

    private Map<Quest, QuestState> questProgressAfter(Set<String> chapterIds) {
        Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
        route.getChapters().stream()
            .filter(chapter -> chapterIds.contains(chapter.getId()))
            .map(ChapterDefinition::getTaskIds)
            .flatMap(List::stream)
            .map(catalog::getTask)
            .map(TaskDefinition::getSteps)
            .flatMap(List::stream)
            .filter(step -> step.getQuest().isPresent())
            .forEach(step -> quests.put(step.getQuest().orElseThrow(), GuideRepositoryTest.questStateAfter(step)));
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
            VarbitID.KOUREND_EASY_REWARD, 1, VarbitID.ZEP_MULTI_GNO, 1, VarbitID.BRUT_FISHING_R, 1);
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
