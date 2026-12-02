package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;

import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class StepHudModelTest {
    private static final String ROUTE_ID = "route";
    private static final String TASK_ID = "first";
    private static final String SUGGESTION_ID = "suggestion";
    private static final AccountState EMPTY_STATE = AccountState.builder().build();
    private static final StepDefinition NOTE =
            StepDefinition.builder(StepType.NOTE, "Check the supplies").build();
    private static final StepDefinition QUEST =
            StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
                    .quest(Quest.WATERFALL_QUEST)
                    .build();
    private static final ItemRequirement COINS = new ItemRequirement(ItemID.COINS, 100, "Coins");

    @Test
    void from_activeStep_showsHeaderTaskTitleAndDescription() {
        TaskDefinition task = task(TASK_ID).steps(List.of(NOTE)).build();

        StepHudModel model = model(task, EMPTY_STATE);

        assertEquals("Ironman Autopilot", model.getHeader());
        assertEquals(task.getTitle(), model.getTaskTitle());
        assertEquals(NOTE.getDescription(), model.getStepText());
        assertTrue(model.getHintLine().isEmpty());
        assertTrue(model.getMissingItemLines().isEmpty());
    }

    @Test
    void from_questStep_showsQuestHelperHint() {
        TaskDefinition task = task(TASK_ID).steps(List.of(QUEST)).build();

        StepHudModel model = model(task, EMPTY_STATE);

        assertEquals(Optional.of("Follow in Quest Helper"), model.getHintLine());
    }

    @Test
    void from_skillStep_showsLiveRealLevelAndTarget() {
        StepDefinition mining =
                StepDefinition.builder(StepType.SKILL_UNTIL, "Train Mining")
                        .skill(Skill.MINING)
                        .targetLevel(30)
                        .build();
        TaskDefinition task = task(TASK_ID).steps(List.of(mining)).build();
        AccountState accountState =
                AccountState.builder().skillLevels(Map.of(Skill.MINING, 14)).build();

        StepHudModel model = model(task, accountState);

        assertEquals(Optional.of("Progress: 14 / 30 Mining"), model.getHintLine());
    }

    @Test
    void from_moreThanFourMissingItems_showsFourFormattedItemsAndOverflowCount() {
        TaskDefinition task =
                task(TASK_ID)
                        .recommendedItems(
                                List.of(
                                        COINS,
                                        new ItemRequirement(ItemID.BRONZE_AXE, 1),
                                        new ItemRequirement(ItemID.TINDERBOX, 1, "Tinderbox"),
                                        new ItemRequirement(ItemID.BRONZE_PICKAXE, 1, "Pickaxe"),
                                        new ItemRequirement(ItemID.KNIFE, 1, "Knife"),
                                        new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                        .build();
        AccountState accountState =
                AccountState.builder()
                        .inventoryItems(Map.of(ItemID.COINS, 40))
                        .bankItems(Map.of(ItemID.COINS, 500))
                        .lastBankSyncEpochMs(10)
                        .build();

        StepHudModel model = model(task, accountState);

        assertEquals(
                List.of(
                        "Coins: 40/100 (bank: 500)",
                        "Item #" + ItemID.BRONZE_AXE + ": 0/1 (bank: 0)",
                        "Tinderbox: 0/1 (bank: 0)",
                        "Pickaxe: 0/1 (bank: 0)",
                        "+2 more"),
                model.getMissingItemLines());
    }

    @ParameterizedTest
    @CsvSource({
        "false, false, false",
        "false, true, true",
        "true, false, false",
        "true, true, false"
    })
    void from_bankSnapshotAndMissingItems_showsSyncNoticeOnlyIfNeeded(
            boolean hasBankSnapshot, boolean hasMissingItems, boolean showsNotice) {
        TaskDefinition task =
                task(TASK_ID)
                        .recommendedItems(hasMissingItems ? List.of(COINS) : List.of())
                        .build();
        AccountState accountState =
                AccountState.builder().lastBankSyncEpochMs(hasBankSnapshot ? 10 : 0).build();

        StepHudModel model = model(task, accountState);

        assertEquals(showsNotice, model.isShowBankSyncNotice());
    }

    @Test
    void from_activeTaskWithoutRemainingSteps_promptsManualCompletion() {
        TaskDefinition task = task(TASK_ID).steps(List.of(QUEST)).build();
        AccountState accountState =
                AccountState.builder()
                        .questStates(Map.of(Quest.WATERFALL_QUEST, QuestState.FINISHED))
                        .build();

        StepHudModel model = model(task, accountState);

        assertEquals(task.getTitle(), model.getTaskTitle());
        assertEquals("All steps done — mark complete", model.getStepText());
        assertTrue(model.getHintLine().isEmpty());
    }

    @Test
    void from_routeCompleted_showsRouteCompletion() {
        TaskDefinition task = task(TASK_ID).steps(List.of(NOTE)).build();
        AccountState accountState =
                AccountState.builder().manualCompletedTaskIds(Set.of(TASK_ID)).build();

        StepHudModel model = model(task, accountState);

        assertEquals("Route complete", model.getTaskTitle());
        assertEquals("All tasks finished", model.getStepText());
        assertTrue(model.getMissingItemLines().isEmpty());
        assertFalse(model.isShowBankSyncNotice());
    }

    @Test
    void from_completedRouteWithFocusedSuggestion_showsSuggestion() {
        TaskDefinition task = task(TASK_ID).build();
        TaskDefinition suggestion = task(SUGGESTION_ID).steps(List.of(NOTE)).build();
        AccountState accountState =
                AccountState.builder().manualCompletedTaskIds(Set.of(TASK_ID)).build();
        AutopilotEngine engine = engine(task, suggestion);
        AutopilotSnapshot snapshot =
                engine.evaluate(
                        AutopilotRequest.builder(ROUTE_ID, accountState)
                                .focusedTaskId(SUGGESTION_ID)
                                .build());

        StepHudModel model = StepHudModel.from(snapshot, accountState).orElseThrow();

        assertEquals(suggestion.getTitle(), model.getTaskTitle());
        assertEquals(NOTE.getDescription(), model.getStepText());
    }

    private static StepHudModel model(TaskDefinition task, AccountState accountState) {
        AutopilotEngine engine = engine(task);
        AutopilotSnapshot snapshot =
                engine.evaluate(AutopilotRequest.builder(ROUTE_ID, accountState).build());
        return StepHudModel.from(snapshot, accountState).orElseThrow();
    }

    private static AutopilotEngine engine(TaskDefinition... tasks) {
        GuideCatalog catalog = GuideCatalog.of(List.of(tasks), List.of(route(ROUTE_ID, TASK_ID)));
        return new AutopilotEngine(catalog, new RequirementEvaluator(catalog));
    }
}
