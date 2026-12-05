package com.ironmanautopilot.ui.model;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.QuestHandoffMode;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.RouteTaskStatus;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

final class AutopilotPanelStateTest {
    private static final String ROUTE_ID = "route";
    private static final String FIRST_TASK = "first";
    private static final String MIDDLE_TASK = "middle";
    private static final String FINAL_TASK = "final";
    private static final String FOCUSED_TASK = "focus";
    private static final AccountState EMPTY_STATE = AccountState.builder().build();
    private static final StepDefinition NOTE = StepDefinition.builder(StepType.NOTE, "Prepare for the quest")
        .dialogHints(List.of("Ask about the waterfall"))
        .build();
    private static final StepDefinition TRAINING = StepDefinition.builder(StepType.SKILL_UNTIL, "Train Thieving")
        .skill(Skill.THIEVING)
        .targetLevel(50)
        .build();
    private static final StepDefinition QUEST = StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
        .quest(Quest.WATERFALL_QUEST)
        .build();

    @ParameterizedTest
    @MethodSource("handoffCases")
    void from_questMetadata_exposesNotesAndHandoffMode(HandoffCase testCase) {
        StepDefinition step = testCase.step;
        String wikiUrl = "https://oldschool.runescape.wiki/w/Waterfall_Quest";
        TaskDefinition task = task(FIRST_TASK).summary("Unlocks experience").wikiUrl(wikiUrl)
            .steps(List.of(step, NOTE)).build();
        GuideCatalog catalog = GuideCatalog.of(List.of(task), List.of(route(ROUTE_ID, FIRST_TASK)));
        AccountState state = AccountState.builder().questStates(Map.of(Quest.WATERFALL_QUEST, testCase.questState)).build();

        ActiveTaskViewModel active = panel(catalog, AutopilotRequest.builder(ROUTE_ID, state)).getActiveTask().orElseThrow();

        assertEquals(Optional.of("Unlocks experience"), active.getSummary());
        assertEquals(Optional.of(wikiUrl), active.getWikiUrl());
        StepRowViewModel row = active.getSteps().get(0);
        assertEquals(testCase.expected, row.getQuestHandoffMode());
        assertEquals(step.getLocationHint(), row.getLocationHint());
        assertEquals(List.of("Check supplies", "Bring coins"), row.getTips());
        assertEquals(QuestHandoffMode.NONE, active.getSteps().get(1).getQuestHandoffMode());
    }

    private static Stream<HandoffCase> handoffCases() {
        StepDefinition.Builder step = StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
            .quest(Quest.WATERFALL_QUEST).tips(List.of("Check supplies", "Bring coins"));
        StepDefinition noLocation = step.build();
        StepDefinition hint = step.locationHint("West bank").build();
        StepDefinition both = step.worldPoint(new WorldLocation(3200, 3200, 0)).build();
        StepDefinition point = StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
            .quest(Quest.WATERFALL_QUEST).tips(List.of("Check supplies", "Bring coins"))
            .worldPoint(new WorldLocation(3200, 3200, 0)).build();
        return Stream.of(
            new HandoffCase(QuestState.NOT_STARTED, point, QuestHandoffMode.GO_TO_START),
            new HandoffCase(QuestState.NOT_STARTED, hint, QuestHandoffMode.GO_TO_START),
            new HandoffCase(QuestState.NOT_STARTED, noLocation, QuestHandoffMode.IN_PROGRESS_HANDOFF),
            new HandoffCase(QuestState.IN_PROGRESS, both, QuestHandoffMode.IN_PROGRESS_HANDOFF));
    }

    private static final class HandoffCase {
        private final QuestState questState;
        private final StepDefinition step;
        private final QuestHandoffMode expected;

        private HandoffCase(QuestState questState, StepDefinition step, QuestHandoffMode expected) {
            this.questState = questState;
            this.step = step;
            this.expected = expected;
        }

        @Override
        public String toString() {
            return questState + ", world point " + step.getWorldPoint().isPresent()
                + ", location hint " + step.getLocationHint().isPresent() + ": " + expected;
        }
    }

    @Test
    void from_loggedOut_hasNoTaskOrRoute() {
        GuideCatalog catalog = routeCatalog();
        SessionViewSnapshot view = new SessionViewSnapshot(SessionPhase.OFFLINE, Optional.empty(), EMPTY_STATE);

        AutopilotPanelState panel = AutopilotPanelState.from(catalog, new RequirementEvaluator(catalog), view);

        assertTrue(panel.getActiveRouteId().isEmpty());
        assertTrue(panel.getActiveTask().isEmpty());
        assertTrue(panel.getChapters().isEmpty());
        assertFalse(panel.isRouteCompleted());
    }

    @ParameterizedTest
    @CsvSource({
        "0,true,false",
        "1,true,true",
        "2,false,true",
        "3,false,true"
    })
    void from_stepCursor_derivesCompletionHandoffAndAvailableActions(
        int index, boolean expectedAdvance, boolean expectedRewind) {
        GuideCatalog catalog = routeCatalog();
        AutopilotRequest.Builder request = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE)
            .stepCursor(Optional.of(new TaskStepCursor(FIRST_TASK, index)));

        ActiveTaskViewModel active = panel(catalog, request).getActiveTask().orElseThrow();

        assertEquals(index, active.getCompletedStepCount());
        assertEquals(3, active.getTotalStepCount());
        assertEquals(index == 2, active.isQuestHelperHandoff());
        assertEquals(index == 2, active.getSteps().get(2).isQuestHelperHandoff());
        assertEquals(expectedAdvance, active.isCanAdvanceStep());
        assertEquals(expectedRewind, active.isCanRewindSteps());
        assertEquals(index == 3, active.isAllStepsDone());
    }

    @Test
    void from_trainingStep_showsCurrentProgressAndOrderedStepStatuses() {
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.THIEVING, 34)).build();
        AutopilotRequest.Builder request = AutopilotRequest.builder(ROUTE_ID, state)
            .stepCursor(Optional.of(new TaskStepCursor(FIRST_TASK, 1)));

        ActiveTaskViewModel active = panel(routeCatalog(), request).getActiveTask().orElseThrow();

        assertEquals(
            List.of(StepRowStatus.DONE, StepRowStatus.CURRENT, StepRowStatus.UPCOMING),
            active.getSteps().stream().map(StepRowViewModel::getStatus).collect(Collectors.toList()));
        assertEquals(List.of("Ask about the waterfall"), active.getSteps().get(0).getDialogHints());
        StepRowViewModel current = active.getSteps().get(1);
        assertEquals("Train Thieving", current.getDescription());
        SkillProgressViewModel progress = current.getSkillProgress().orElseThrow();
        assertEquals(Skill.THIEVING, progress.getSkill());
        assertEquals("Thieving", progress.getSkillName());
        assertEquals(68, progress.getPercent());
        assertEquals("34 / 50", progress.getLabel());
    }

    @ParameterizedTest
    @CsvSource({"-3,0", "34,68", "60,100"})
    void getPercent_skillProgress_clampsToValidRange(int level, int expectedPercent) {
        SkillProgressViewModel progress = new SkillProgressViewModel(Skill.THIEVING, level, 50);

        assertEquals(expectedPercent, progress.getPercent());
    }

    @ParameterizedTest
    @MethodSource("itemStates")
    void from_requiredItem_reportsAvailabilityAndCollapseState(
            AccountState state, ItemChecklistStatus expectedStatus, String expectedSummary) {
        TaskDefinition required = task(FIRST_TASK)
            .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 500, "Coins")))
            .build();
        GuideCatalog catalog = GuideCatalog.of(List.of(required), List.of(route(ROUTE_ID, FIRST_TASK)));

        AutopilotPanelState panel = panel(catalog, AutopilotRequest.builder(ROUTE_ID, state));

        ActiveTaskViewModel active = panel.getActiveTask().orElseThrow();
        ItemChecklistRow item = active.getItems().get(0);
        assertEquals("Coins", item.getLabel());
        assertEquals(ItemID.COINS, item.getItemId());
        assertEquals(500, item.getRequiredQuantity());
        assertEquals(expectedStatus, item.getStatus());
        assertEquals(expectedSummary, item.getStatusSummary());
        assertEquals(state.hasBankSnapshot(), item.isBankSynced());
        assertEquals(expectedStatus == ItemChecklistStatus.ON_PERSON, active.isAllItemsReady());
    }

    @Test
    void from_withdrawStep_usesStepSuppliesAndIncludesOwnedRows() {
        StepDefinition withdraw = StepDefinition.builder(StepType.WITHDRAW_BANK, "Withdraw supplies")
            .items(List.of(new ItemRequirement(ItemID.COINS, 500), new ItemRequirement(ItemID.BRONZE_AXE, 1)))
            .build();
        TaskDefinition required = task(FIRST_TASK)
            .steps(List.of(withdraw))
            .recommendedItems(List.of(new ItemRequirement(ItemID.SPADE, 1)))
            .build();
        GuideCatalog catalog = GuideCatalog.of(List.of(required), List.of(route(ROUTE_ID, FIRST_TASK)));
        AccountState state = AccountState.builder().equipmentItems(Map.of(ItemID.BRONZE_AXE, 1)).build();

        ActiveTaskViewModel active = panel(catalog, AutopilotRequest.builder(ROUTE_ID, state))
            .getActiveTask().orElseThrow();

        assertEquals(2, active.getItems().size());
        assertEquals("Item #" + ItemID.COINS, active.getItems().get(0).getLabel());
        assertEquals("1/1", active.getItems().get(1).getStatusSummary());
        assertEquals(1L, active.getItems().get(1).getOnPersonQuantity());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void from_prerequisiteAlternatives_preservesEitherConditionForCollapse(boolean met) {
        TaskDefinition required = task(FIRST_TASK)
            .prerequisites(new AllOfRequirement(List.of(
                new SkillRequirement(Skill.THIEVING, 5),
                new AnyOfRequirement(List.of(
                    new QuestRequirement(Quest.WATERFALL_QUEST, QuestState.FINISHED),
                    new SkillRequirement(Skill.FISHING, 25))))))
            .build();
        GuideCatalog catalog = GuideCatalog.of(List.of(required), List.of(route(ROUTE_ID, FIRST_TASK)));
        AccountState state = AccountState.builder()
            .skillLevels(Map.of(Skill.THIEVING, 5))
            .questStates(Map.of(Quest.WATERFALL_QUEST, met ? QuestState.FINISHED : QuestState.NOT_STARTED))
            .build();

        ActiveTaskViewModel active = panel(catalog, AutopilotRequest.builder(ROUTE_ID, state))
            .getActiveTask().orElseThrow();

        assertEquals(met, active.isAllPrerequisitesMet());
        assertEquals(List.of(
            new PrerequisiteRow("Thieving 5", true, Optional.of(Skill.THIEVING)),
            new PrerequisiteRow("(Waterfall Quest or Fishing 25 (now 1))", met, Optional.empty())),
            active.getPrerequisites());
    }

    @Test
    void from_pendingTask_skipsPastAlreadySkippedTaskForUpNext() {
        AccountState state = AccountState.builder().skippedTaskIds(Set.of(MIDDLE_TASK)).build();

        AutopilotPanelState panel = panel(routeCatalog(), AutopilotRequest.builder(ROUTE_ID, state));

        ActiveTaskViewModel active = panel.getActiveTask().orElseThrow();
        assertEquals(Optional.of(new UpNextViewModel(FINAL_TASK, "Task final", 15)), active.getUpNext());
        assertEquals(1, panel.getSkippedCount());
    }

    @Test
    void from_finalRouteTask_hasNoUpNext() {
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(FIRST_TASK, MIDDLE_TASK)).build();

        ActiveTaskViewModel active = panel(routeCatalog(), AutopilotRequest.builder(ROUTE_ID, state))
            .getActiveTask().orElseThrow();

        assertEquals(FINAL_TASK, active.getTaskId());
        assertTrue(active.getUpNext().isEmpty());
        assertFalse(active.isAllStepsDone());
    }

    @Test
    void from_focusedTaskOutsideRoute_omitsRoutePeekAhead() {
        AutopilotRequest.Builder request = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE).focusedTaskId(FOCUSED_TASK);

        AutopilotPanelState panel = panel(routeCatalog(), request);

        ActiveTaskViewModel active = panel.getActiveTask().orElseThrow();
        assertEquals(FOCUSED_TASK, active.getTaskId());
        assertTrue(active.getUpNext().isEmpty());
    }

    @Test
    void from_mixedRouteStatuses_preservesChapterOrderCountsAndOverrides() {
        AccountState state = AccountState.builder()
            .manualCompletedTaskIds(Set.of(FIRST_TASK))
            .skippedTaskIds(Set.of(MIDDLE_TASK))
            .build();

        AutopilotPanelState panel = panel(routeCatalog(), AutopilotRequest.builder(ROUTE_ID, state));

        assertEquals(Optional.of(ROUTE_ID), panel.getActiveRouteId());
        assertEquals(1, panel.getCompletedCount());
        assertEquals(3, panel.getTotalCount());
        assertEquals(33, panel.getProgressPercent());
        assertEquals(List.of("Start", "Finish"),
            panel.getChapters().stream().map(ChapterViewModel::getTitle).collect(Collectors.toList()));
        ChapterViewModel start = panel.getChapters().get(0);
        assertEquals(1, start.getCompletedCount());
        assertEquals(2, start.getTotalCount());
        assertFalse(start.isContainsActiveTask());
        assertEquals(RouteTaskStatus.COMPLETED, start.getTasks().get(0).getStatus());
        assertTrue(start.getTasks().get(0).isManuallyCompleted());
        assertEquals(RouteTaskStatus.SKIPPED, start.getTasks().get(1).getStatus());
        assertTrue(start.getTasks().get(1).isSkipped());
        ChapterViewModel finish = panel.getChapters().get(1);
        assertTrue(finish.isContainsActiveTask());
        assertTrue(finish.getTasks().get(0).isActive());
    }

    @Test
    void from_finishedRoute_reportsCompletedWithoutActiveTask() {
        AccountState state = AccountState.builder()
            .manualCompletedTaskIds(Set.of(FIRST_TASK, FINAL_TASK))
            .skippedTaskIds(Set.of(MIDDLE_TASK))
            .build();

        AutopilotPanelState panel = panel(routeCatalog(), AutopilotRequest.builder(ROUTE_ID, state));

        assertTrue(panel.isRouteCompleted());
        assertEquals(2, panel.getCompletedCount());
        assertEquals(1, panel.getSkippedCount());
        assertEquals(3, panel.getTotalCount());
        assertTrue(panel.getActiveTask().isEmpty());
    }

    private static GuideCatalog routeCatalog() {
        RouteDefinition route = RouteDefinition.builder(ROUTE_ID, "Test route", "Test data")
            .chapters(List.of(
                new ChapterDefinition("start", "Start", List.of(FIRST_TASK, MIDDLE_TASK)),
                new ChapterDefinition("finish", "Finish", List.of(FINAL_TASK))))
            .build();

        return GuideCatalog.of(
            List.of(
                task(FIRST_TASK).steps(List.of(NOTE, TRAINING, QUEST)).build(),
                task(MIDDLE_TASK).build(),
                task(FINAL_TASK).estimatedMinutes(15).build(),
                task(FOCUSED_TASK).build()),
            List.of(route));
    }

    private static AutopilotPanelState panel(GuideCatalog catalog, AutopilotRequest.Builder builder) {
        RequirementEvaluator evaluator = new RequirementEvaluator(catalog);
        AutopilotRequest request = builder.build();
        AutopilotSnapshot snapshot = new AutopilotEngine(catalog, evaluator).evaluate(request);

        return AutopilotPanelState.from(
            catalog,
            evaluator,
            new SessionViewSnapshot(SessionPhase.SYNCED, Optional.of(snapshot), request.getAccountState()));
    }

    private static Stream<Arguments> itemStates() {
        return Stream.of(
            Arguments.of(AccountState.builder().inventoryItems(Map.of(ItemID.COINS, 500)).build(),
                ItemChecklistStatus.ON_PERSON, "500/500"),
            Arguments.of(AccountState.builder().bankItems(Map.of(ItemID.COINS, 500)).lastBankSyncEpochMs(1).build(),
                ItemChecklistStatus.IN_BANK, "0/500 (500 bank)"),
            Arguments.of(AccountState.builder().bankItems(Map.of(ItemID.COINS, 5)).lastBankSyncEpochMs(1).build(),
                ItemChecklistStatus.IN_BANK, "0/500 (5 bank)"),
            Arguments.of(AccountState.builder().lastBankSyncEpochMs(1).build(),
                ItemChecklistStatus.MISSING, "0/500 (0 bank)"),
            Arguments.of(EMPTY_STATE, ItemChecklistStatus.MISSING, "0/500 (sync bank)"));
    }
}
