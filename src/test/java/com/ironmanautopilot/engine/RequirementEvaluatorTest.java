package com.ironmanautopilot.engine;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.model.AllQuestsRequirement;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.CombatLevelRequirement;
import com.ironmanautopilot.model.CombinedSkillRequirement;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.state.AccountState;
import java.util.List;
import java.util.Map;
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

public final class RequirementEvaluatorTest {
    private static final Quest QUEST = Quest.WATERFALL_QUEST;
    private static final AccountState EMPTY_STATE = AccountState.builder().build();
    private final RequirementEvaluator evaluator = evaluator();

    @Test
    void evaluate_skillAtThreshold_isSatisfied() {
        Requirement skill = new SkillRequirement(Skill.MINING, 30);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.MINING, 30)).build();

        RequirementEvaluation result = evaluator.evaluate(skill, state);

        assertTrue(result.isSatisfied());
        assertEquals(0, result.getMissingCount());
    }

    @ParameterizedTest(name = "{0} satisfies required quest state {1}: {2}")
    @CsvSource({
        "NOT_STARTED, NOT_STARTED, true",
        "NOT_STARTED, IN_PROGRESS, false",
        "NOT_STARTED, FINISHED, false",
        "IN_PROGRESS, NOT_STARTED, false",
        "IN_PROGRESS, IN_PROGRESS, true",
        "IN_PROGRESS, FINISHED, false",
        "FINISHED, NOT_STARTED, false",
        "FINISHED, IN_PROGRESS, true",
        "FINISHED, FINISHED, true"
    })
    void isSatisfied_questState_matchesExpectedState(QuestState actual, QuestState required, boolean expected) {
        QuestRequirement requirement = new QuestRequirement(QUEST, required);
        AccountState state = AccountState.builder().questStates(Map.of(QUEST, actual)).build();

        boolean satisfied = evaluator.isSatisfied(requirement, state);

        assertEquals(expected, satisfied);
    }

    @ParameterizedTest
    @CsvSource({"72, false", "73, true"})
    void isSatisfied_combatLevel_checksExactLevel85Boundary(int meleeLevel, boolean expected) {
        CombatLevelRequirement combat = new CombatLevelRequirement(85);
        AccountState state = AccountState.builder().skillLevels(Map.of(
            Skill.ATTACK, meleeLevel, Skill.STRENGTH, meleeLevel, Skill.DEFENCE, 60,
            Skill.HITPOINTS, 70, Skill.PRAYER, 43)).build();

        assertEquals(expected, evaluator.isSatisfied(combat, state));
    }

    @ParameterizedTest
    @CsvSource({"RANGED, 51, 29", "RANGED, 52, 30", "MAGIC, 51, 29", "MAGIC, 52, 30"})
    void currentLevel_oddStyleLevel_floorsStyleBeforeCombining(Skill style, int level, int expected) {
        AccountState state = AccountState.builder().skillLevels(Map.of(style, level, Skill.HITPOINTS, 20)).build();

        assertEquals(expected, new CombatLevelRequirement(3).currentLevel(state));
    }

    @Test
    void currentLevel_missingSyntheticHitpoints_usesFreshAccountHitpoints() {
        CombatLevelRequirement combat = new CombatLevelRequirement(3);
        AccountState fresh = AccountState.builder().skillLevels(Map.of(Skill.HITPOINTS, 10)).build();

        assertEquals(3, combat.currentLevel(EMPTY_STATE));
        assertEquals(3, combat.currentLevel(fresh));
    }

    @ParameterizedTest
    @CsvSource({"2", "127"})
    void constructor_combatLevelOutOfRange_rejectsThreshold(int level) {
        assertThrows(IllegalArgumentException.class, () -> new CombatLevelRequirement(level));
    }

    @Test
    void isSatisfied_maximumCombatLevel_acceptsMaxedCombatSkills() {
        Requirement requirement = new CombatLevelRequirement(126);
        AccountState state = AccountState.builder().skillLevels(Map.of(
            Skill.ATTACK, 99, Skill.STRENGTH, 99, Skill.DEFENCE, 99, Skill.HITPOINTS, 99,
            Skill.MAGIC, 99, Skill.RANGED, 99, Skill.PRAYER, 99)).build();

        assertTrue(evaluator.isSatisfied(requirement, state));
    }

    @ParameterizedTest
    @CsvSource({"2, 1", "198, 99"})
    void isSatisfied_combinedSkillAtInclusiveBounds_acceptsMatchingLevels(int threshold, int skillLevel) {
        Requirement requirement = new CombinedSkillRequirement(List.of(Skill.ATTACK, Skill.STRENGTH), threshold);
        AccountState state = AccountState.builder()
            .skillLevels(Map.of(Skill.ATTACK, skillLevel, Skill.STRENGTH, skillLevel))
            .build();

        assertTrue(evaluator.isSatisfied(requirement, state));
    }

    @Test
    void isSatisfied_completedQuestCountExceedsTotal_rejectsInconsistentSnapshot() {
        AccountState state = AccountState.builder()
            .varbits(Map.of(VarbitID.QUESTS_COMPLETED_COUNT, 184, VarbitID.QUESTS_TOTAL_COUNT, 183))
            .build();

        assertFalse(evaluator.isSatisfied(new AllQuestsRequirement(), state));
    }

    @ParameterizedTest
    @CsvSource({"70, 59, false", "70, 60, true", "99, 31, true"})
    void isSatisfied_combinedSkill_checksTheSum(int attack, int strength, boolean expected) {
        Requirement combined = new CombinedSkillRequirement(List.of(Skill.ATTACK, Skill.STRENGTH), 130);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.ATTACK, attack, Skill.STRENGTH, strength)).build();

        assertEquals(expected, evaluator.isSatisfied(combined, state));
    }

    @ParameterizedTest
    @CsvSource({"ATTACK, ATTACK, 130", "ATTACK, STRENGTH, 1", "ATTACK, STRENGTH, 199"})
    void constructor_invalidCombinedSkillRequirement_rejectsInput(Skill first, Skill second, int level) {
        assertThrows(IllegalArgumentException.class, () -> new CombinedSkillRequirement(List.of(first, second), level));
    }

    @Test
    void constructor_combinedSkillNeedsTwoDistinctSkills_rejectsSingleSkill() {
        assertThrows(IllegalArgumentException.class, () -> new CombinedSkillRequirement(List.of(Skill.ATTACK), 30));
    }

    @Test
    void evaluate_varbitAndVarpThresholds_useTheirOwnValues() {
        int varbitId = VarbitID.STAMINA_ACTIVE;
        int varpId = VarPlayerID.MCANNON;
        Requirement missingVarp = new VarpRequirement(varpId, 6);
        Requirement requirement = new AllOfRequirement(
            List.of(new VarbitRequirement(varbitId, 7), new VarpRequirement(varpId, 5), missingVarp));
        AccountState state = AccountState.builder().varbits(Map.of(varbitId, 7)).varps(Map.of(varpId, 5)).build();

        RequirementEvaluation result = evaluator.evaluate(requirement, state);

        assertEquals(List.of(missingVarp), result.getMissingRequirements());
    }

    @ParameterizedTest
    @CsvSource({"1, false", "2, true", "4, true", "5, false"})
    void isSatisfied_boundedVarbit_checksBothInclusiveBounds(int value, boolean expected) {
        Requirement requirement = new VarbitRequirement(VarbitID.STAMINA_ACTIVE, 2, 4);
        AccountState state = AccountState.builder().varbits(Map.of(VarbitID.STAMINA_ACTIVE, value)).build();

        assertEquals(expected, evaluator.isSatisfied(requirement, state));
    }

    @Test
    void evaluate_itemRequirements_useTheirRespectiveContainers() {
        int itemId = ItemID.COINS;
        Requirement missingInventory = new ItemQuantityRequirement(RequirementType.ITEM_INVENTORY, itemId, 3);
        Requirement missingBank = new ItemQuantityRequirement(RequirementType.ITEM_BANK, itemId, 6);
        Requirement missingOwned = new ItemQuantityRequirement(RequirementType.ITEM_OWNED, itemId, 11);
        Requirement requirement =
            new AllOfRequirement(List.of(new ItemQuantityRequirement(RequirementType.ITEM_INVENTORY, itemId, 2),
                new ItemQuantityRequirement(RequirementType.ITEM_BANK, itemId, 5),
                new ItemQuantityRequirement(RequirementType.ITEM_OWNED, itemId, 10),
                missingInventory,
                missingBank,
                missingOwned));
        AccountState state = AccountState.builder()
                                 .inventoryItems(Map.of(itemId, 2))
                                 .equipmentItems(Map.of(itemId, 3))
                                 .bankItems(Map.of(itemId, 5))
                                 .build();

        RequirementEvaluation result = evaluator.evaluate(requirement, state);

        assertEquals(List.of(missingInventory, missingBank, missingOwned), result.getMissingRequirements());
    }

    @Test
    void evaluate_manualRequirement_returnsMissingEvenWithManualCompletionIds() {
        Requirement requirement = new ManualRequirement();
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of("checklist")).build();

        RequirementEvaluation result = evaluator.evaluate(requirement, state);

        assertFalse(result.isSatisfied());
        assertEquals(List.of(requirement), result.getMissingRequirements());
        assertEquals(1, result.getMissingCount());
    }

    @Test
    void isTaskCompleted_manualTaskCheckedOff_returnsTrue() {
        TaskDefinition manual = task("manual").build();
        RequirementEvaluator evaluator = evaluator(manual);
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(manual.getId())).build();

        boolean completed = evaluator.isTaskCompleted(manual, state);

        assertTrue(completed);
    }

    @Test
    void isTaskCompleted_repeatableTaskById_ignoresSavedManualCompletion() {
        TaskDefinition repeatable = task("zaff").repeatable(true)
            .completion(new VarbitRequirement(VarbitID.ZAFF_LAST_CLAIMED, 1))
            .build();
        RequirementEvaluator evaluator = evaluator(repeatable);
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(repeatable.getId())).build();

        assertFalse(evaluator.isTaskCompleted(repeatable.getId(), state));
    }

    @Test
    void isTaskCompleted_completionReferencesAnotherTask_usesAutomaticCompletion() {
        TaskDefinition training = task("training").completion(new SkillRequirement(Skill.MINING, 15)).build();
        TaskDefinition unlock = task("unlock").completion(new TaskCompletedRequirement(training.getId())).build();
        RequirementEvaluator evaluator = evaluator(training, unlock);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.MINING, 15)).build();

        boolean completed = evaluator.isTaskCompleted(unlock.getId(), state);

        assertTrue(completed);
    }

    @Test
    void isSatisfied_taskCompletedReferencesManualTask_usesManualCompletion() {
        TaskDefinition task = task("manual").build();
        RequirementEvaluator evaluator = evaluator(task);
        Requirement requirement = new TaskCompletedRequirement(task.getId());
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(task.getId())).build();

        boolean satisfied = evaluator.isSatisfied(requirement, state);

        assertTrue(satisfied);
    }

    @Test
    void evaluate_taskCompletedReferencesSkippedTask_returnsMissingTaskRequirement() {
        TaskDefinition training = task("training").completion(new SkillRequirement(Skill.MINING, 15)).build();
        RequirementEvaluator evaluator = evaluator(training);
        Requirement requirement = new TaskCompletedRequirement(training.getId());
        AccountState state = AccountState.builder().skippedTaskIds(Set.of(training.getId())).build();

        RequirementEvaluation result = evaluator.evaluate(requirement, state);

        assertEquals(List.of(requirement), result.getMissingRequirements());
    }

    @Test
    void evaluate_taskCompletedReferencesUnknownTask_returnsMissingTaskRequirement() {
        Requirement requirement = new TaskCompletedRequirement("unknown");

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertEquals(List.of(requirement), result.getMissingRequirements());
    }

    @Test
    void isTaskCompleted_externalTaskIntroducesRecursiveDependency_returnsFalse() {
        TaskDefinition manual = task("manual").build();
        TaskDefinition dependent = task("dependent").completion(new TaskCompletedRequirement(manual.getId())).build();
        RequirementEvaluator evaluator = evaluator(manual, dependent);
        TaskDefinition recursive =
            task(manual.getId()).completion(new TaskCompletedRequirement(dependent.getId())).build();

        boolean completed = evaluator.isTaskCompleted(recursive, EMPTY_STATE);

        assertFalse(completed);
    }

    @Test
    void isTaskCompleted_skillThresholdReachedAcrossSnapshots_recomputesAutomaticCompletion() {
        int targetLevel = 15;
        TaskDefinition training = task("training").completion(new SkillRequirement(Skill.MINING, targetLevel)).build();
        RequirementEvaluator evaluator = evaluator(training);
        AccountState belowTarget = AccountState.builder().skillLevels(Map.of(Skill.MINING, targetLevel - 1)).build();
        AccountState atTarget = AccountState.builder().skillLevels(Map.of(Skill.MINING, targetLevel)).build();

        boolean completedBelowTarget = evaluator.isTaskCompleted(training.getId(), belowTarget);
        boolean completedAtTarget = evaluator.isTaskCompleted(training.getId(), atTarget);

        assertFalse(completedBelowTarget);
        assertTrue(completedAtTarget);
    }

    @Test
    void evaluate_emptyAllOf_isSatisfied() {
        Requirement requirement = new AllOfRequirement(List.of());

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertTrue(result.isSatisfied());
    }

    @Test
    void evaluate_emptyAnyOf_returnsMissingGroup() {
        Requirement requirement = new AnyOfRequirement(List.of());

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertEquals(List.of(requirement), result.getMissingRequirements());
    }

    @Test
    void evaluate_anyOfHasSatisfiedBranch_isSatisfied() {
        Requirement requirement = new AnyOfRequirement(
            List.of(new SkillRequirement(Skill.MINING, 2), new SkillRequirement(Skill.FISHING, 1)));

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertTrue(result.isSatisfied());
    }

    @Test
    void evaluate_nestedAllOfAndAnyOf_returnsClosestBranchLeavesInOrder() {
        Requirement mining = new SkillRequirement(Skill.MINING, 2);
        Requirement fishing = new SkillRequirement(Skill.FISHING, 2);
        Requirement crafting = new SkillRequirement(Skill.CRAFTING, 2);
        Requirement cooking = new SkillRequirement(Skill.COOKING, 2);
        Requirement requirement = new AllOfRequirement(
            List.of(new AnyOfRequirement(List.of(new AllOfRequirement(List.of(mining, fishing)), crafting, cooking)),
                new AllOfRequirement(List.of(new SkillRequirement(Skill.FIREMAKING, 1), fishing))));

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertEquals(List.of(crafting, fishing), result.getMissingRequirements());
        assertEquals(2, result.getMissingCount());
    }

    private static RequirementEvaluator evaluator(TaskDefinition... tasks) {
        return new RequirementEvaluator(GuideRepository.of(List.of(tasks), List.of()));
    }
}
