package com.ironmanautopilot.engine;

import static com.ironmanautopilot.engine.EngineFixtures.task;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public final class RequirementEvaluatorTest {
    private static final Quest QUEST = Quest.WATERFALL_QUEST;
    private static final AccountState EMPTY_STATE = AccountState.builder().build();
    private final RequirementEvaluator evaluator = evaluator();

    @Test
    public void evaluate_skillAtThreshold_isSatisfied() {
        Requirement skill = new SkillRequirement(Skill.MINING, 30);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.MINING, 30)).build();

        RequirementEvaluation result = evaluator.evaluate(skill, state);

        assertTrue(result.isSatisfied());
        assertEquals(0, result.getMissingCount());
    }

    @Test
    public void evaluate_requireFinished_matchesOnlyFinishedQuest() {
        QuestRequirement requirement = new QuestRequirement(QUEST, QuestState.FINISHED);

        Set<QuestState> matchingStates = matchingQuestStates(requirement);

        assertEquals(Set.of(QuestState.FINISHED), matchingStates);
    }

    @Test
    public void evaluate_requireInProgress_matchesInProgressAndFinishedQuest() {
        QuestRequirement requirement = new QuestRequirement(QUEST, QuestState.IN_PROGRESS);

        Set<QuestState> matchingStates = matchingQuestStates(requirement);

        assertEquals(Set.of(QuestState.IN_PROGRESS, QuestState.FINISHED), matchingStates);
    }

    @Test
    public void evaluate_requireNotStarted_matchesOnlyNotStartedQuest() {
        QuestRequirement requirement = new QuestRequirement(QUEST, QuestState.NOT_STARTED);

        Set<QuestState> matchingStates = matchingQuestStates(requirement);

        assertEquals(Set.of(QuestState.NOT_STARTED), matchingStates);
    }

    @Test
    public void evaluate_varbitAndVarpThresholds_useTheirOwnValues() {
        int varbitId = VarbitID.STAMINA_ACTIVE;
        int varpId = VarPlayerID.MCANNON;
        Requirement missingVarp = new VarpRequirement(varpId, 6);
        Requirement requirement = new AllOfRequirement(
            List.of(new VarbitRequirement(varbitId, 7), new VarpRequirement(varpId, 5), missingVarp));
        AccountState state = AccountState.builder().varbits(Map.of(varbitId, 7)).varps(Map.of(varpId, 5)).build();

        RequirementEvaluation result = evaluator.evaluate(requirement, state);

        assertEquals(List.of(missingVarp), result.getMissingRequirements());
    }

    @Test
    public void evaluate_itemRequirements_useTheirRespectiveContainers() {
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
    public void evaluate_manualRequirement_returnsMissingEvenWithManualCompletionIds() {
        Requirement requirement = new ManualRequirement();
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of("checklist")).build();

        RequirementEvaluation result = evaluator.evaluate(requirement, state);

        assertFalse(result.isSatisfied());
        assertEquals(List.of(requirement), result.getMissingRequirements());
        assertEquals(1, result.getMissingCount());
    }

    @Test
    public void isTaskCompleted_manualTaskCheckedOff_returnsTrue() {
        TaskDefinition manual = task("manual").build();
        RequirementEvaluator evaluator = evaluator(manual);
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(manual.getId())).build();

        boolean completed = evaluator.isTaskCompleted(manual, state);

        assertTrue(completed);
    }

    @Test
    public void isTaskCompleted_completionReferencesAnotherTask_usesAutomaticCompletion() {
        TaskDefinition training = task("training").completion(new SkillRequirement(Skill.MINING, 15)).build();
        TaskDefinition unlock = task("unlock").completion(new TaskCompletedRequirement(training.getId())).build();
        RequirementEvaluator evaluator = evaluator(training, unlock);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.MINING, 15)).build();

        boolean completed = evaluator.isTaskCompleted(unlock.getId(), state);

        assertTrue(completed);
    }

    @Test
    public void evaluate_taskCompletedReferencesManualTask_usesManualCompletion() {
        TaskDefinition task = task("manual").build();
        RequirementEvaluator evaluator = evaluator(task);
        Requirement requirement = new TaskCompletedRequirement(task.getId());
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(task.getId())).build();

        boolean satisfied = evaluator.isSatisfied(requirement, state);

        assertTrue(satisfied);
    }

    @Test
    public void evaluate_taskCompletedReferencesSkippedTask_returnsMissingTaskRequirement() {
        TaskDefinition training = task("training").completion(new SkillRequirement(Skill.MINING, 15)).build();
        RequirementEvaluator evaluator = evaluator(training);
        Requirement requirement = new TaskCompletedRequirement(training.getId());
        AccountState state = AccountState.builder().skippedTaskIds(Set.of(training.getId())).build();

        RequirementEvaluation result = evaluator.evaluate(requirement, state);

        assertEquals(List.of(requirement), result.getMissingRequirements());
    }

    @Test
    public void evaluate_taskCompletedReferencesUnknownTask_returnsMissingTaskRequirement() {
        Requirement requirement = new TaskCompletedRequirement("unknown");

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertEquals(List.of(requirement), result.getMissingRequirements());
    }

    @Test
    public void isTaskCompleted_externalTaskIntroducesRecursiveDependency_returnsFalse() {
        TaskDefinition manual = task("manual").build();
        TaskDefinition dependent = task("dependent").completion(new TaskCompletedRequirement(manual.getId())).build();
        RequirementEvaluator evaluator = evaluator(manual, dependent);
        TaskDefinition recursive =
            task(manual.getId()).completion(new TaskCompletedRequirement(dependent.getId())).build();

        boolean completed = evaluator.isTaskCompleted(recursive, EMPTY_STATE);

        assertFalse(completed);
    }

    @Test
    public void evaluate_sameTaskAcrossAccountStates_recomputesCompletion() {
        TaskDefinition task = task("manual").build();
        RequirementEvaluator evaluator = evaluator(task);
        Requirement requirement = new TaskCompletedRequirement(task.getId());
        AccountState checkedOff = AccountState.builder().manualCompletedTaskIds(Set.of(task.getId())).build();

        List<Boolean> results =
            List.of(evaluator.isSatisfied(requirement, EMPTY_STATE), evaluator.isSatisfied(requirement, checkedOff));

        assertEquals(List.of(false, true), results);
    }

    @Test
    public void evaluate_emptyAllOf_isSatisfied() {
        Requirement requirement = new AllOfRequirement(List.of());

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertTrue(result.isSatisfied());
    }

    @Test
    public void evaluate_emptyAnyOf_returnsMissingGroup() {
        Requirement requirement = new AnyOfRequirement(List.of());

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertEquals(List.of(requirement), result.getMissingRequirements());
    }

    @Test
    public void evaluate_anyOfHasSatisfiedBranch_isSatisfied() {
        Requirement requirement = new AnyOfRequirement(
            List.of(new SkillRequirement(Skill.MINING, 2), new SkillRequirement(Skill.FISHING, 1)));

        RequirementEvaluation result = evaluator.evaluate(requirement, EMPTY_STATE);

        assertTrue(result.isSatisfied());
    }

    @Test
    public void evaluate_nestedAllOfAndAnyOf_returnsClosestBranchLeavesInOrder() {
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

    private Set<QuestState> matchingQuestStates(QuestRequirement requirement) {
        return Arrays.stream(QuestState.values())
            .filter(actual
                -> evaluator.isSatisfied(
                    requirement, AccountState.builder().questStates(Map.of(QUEST, actual)).build()))
            .collect(Collectors.toSet());
    }

    private static RequirementEvaluator evaluator(TaskDefinition... tasks) {
        return new RequirementEvaluator(GuideRepository.of(List.of(tasks), List.of()));
    }
}
