package com.ironmanautopilot.engine;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

public final class AutopilotEngineTest {
    private static final String ROUTE_ID = "test-route";
    private static final String TASK_ID = "task";
    private static final AccountState EMPTY_STATE = AccountState.builder().build();
    private static final WorldLocation DESTINATION = new WorldLocation(3200, 3200, 0);
    private static final StepDefinition NOTE = StepDefinition.builder(StepType.NOTE, "Check off the task").build();

    @Test
    void evaluate_routeWithCompletedAndSkippedTasks_selectsFirstPendingTask() {
        TaskDefinition completed = task("mining").completion(new SkillRequirement(Skill.MINING, 20)).build();
        TaskDefinition skipped = task("skipped").build();
        TaskDefinition active = task("active").build();
        TaskDefinition upcoming = task("upcoming").build();
        RouteDefinition route =
            RouteDefinition.builder(ROUTE_ID, "Test route", "Test data")
                .chapters(List.of(new ChapterDefinition("start", "Start", List.of(completed.getId(), skipped.getId())),
                    new ChapterDefinition("finish", "Finish", List.of(active.getId(), upcoming.getId()))))
                .build();
        AutopilotEngine engine = engine(route, completed, skipped, active, upcoming);
        AccountState state = AccountState.builder()
                                 .skillLevels(Map.of(Skill.MINING, 20))
                                 .skippedTaskIds(Set.of(completed.getId(), skipped.getId()))
                                 .build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(route, snapshot.getRoute());
        assertEquals(
            List.of(
                RouteTaskStatus.COMPLETED,
                RouteTaskStatus.SKIPPED,
                RouteTaskStatus.ACTIVE,
                RouteTaskStatus.UPCOMING),
            statuses(snapshot));
        assertEquals("finish", snapshot.getRouteEntries().get(2).getChapterId());
        assertEquals("Finish", snapshot.getRouteEntries().get(2).getChapterTitle());
        assertEquals(active, snapshot.getRouteEntries().get(2).getTask());
        assertEquals(1, snapshot.getCompletedCount());
        assertEquals(1, snapshot.getSkippedCount());
        assertEquals(4, snapshot.getTotalCount());
        assertEquals(Optional.of(active), snapshot.getActiveTask());
        assertFalse(snapshot.isRouteCompleted());
    }

    @Test
    void evaluate_allRouteTasksFinishedOrSkipped_completesRoute() {
        TaskDefinition completed = task("completed").build();
        TaskDefinition skipped = task("skipped").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, completed.getId(), skipped.getId()), completed, skipped);
        AccountState state = AccountState.builder()
                                 .manualCompletedTaskIds(Set.of(completed.getId()))
                                 .skippedTaskIds(Set.of(skipped.getId()))
                                 .build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertTrue(snapshot.isRouteCompleted());
        assertEquals(Optional.empty(), snapshot.getActiveTask());
        assertEquals(Optional.empty(), snapshot.getActiveStep());
        assertEquals(Optional.empty(), snapshot.getNextStepCursor());
        assertEquals(-1, snapshot.getActiveStepIndex());
        assertTrue(snapshot.getMissingItems().isEmpty());
    }

    @Test
    void evaluate_focusedTaskLaterInRoute_setsItsEntryActive() {
        TaskDefinition first = task("first").build();
        TaskDefinition focused = task("focused").steps(List.of(NOTE)).build();
        AutopilotEngine engine = engine(route(ROUTE_ID, first.getId(), focused.getId()), first, focused);
        AutopilotRequest request =
            AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE).focusedTaskId(focused.getId()).build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(Optional.of(focused), snapshot.getActiveTask());
        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
        assertTrue(snapshot.isUsingFocusedTask());
        assertEquals(List.of(RouteTaskStatus.UPCOMING, RouteTaskStatus.ACTIVE), statuses(snapshot));
    }

    @Test
    void evaluate_focusedTaskOutsideCompletedRoute_routeRemainsCompleted() {
        TaskDefinition routeTask = task("route-task").build();
        TaskDefinition focused = task("focused").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, routeTask.getId()), routeTask, focused);
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(routeTask.getId())).build();
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, state).focusedTaskId(focused.getId()).build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(Optional.of(focused), snapshot.getActiveTask());
        assertTrue(snapshot.isUsingFocusedTask());
        assertTrue(snapshot.isRouteCompleted());
        assertEquals(List.of(RouteTaskStatus.COMPLETED), statuses(snapshot));
    }

    @Test
    void evaluate_focusedTaskCompleted_ignoresItsCursorForReplacementTask() {
        StepDefinition first = travelStep(0);
        TaskDefinition routeTask = task("route-task").steps(List.of(first, NOTE)).build();
        TaskDefinition focused = task("focused").steps(List.of(first, NOTE)).build();
        AutopilotEngine engine = engine(route(ROUTE_ID, routeTask.getId()), routeTask, focused);
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(focused.getId())).build();
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, state)
            .focusedTaskId(focused.getId())
            .stepCursor(Optional.of(new TaskStepCursor(focused.getId(), 1)))
            .build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(Optional.of(routeTask), snapshot.getActiveTask());
        assertEquals(Optional.of(first), snapshot.getActiveStep());
        assertEquals(0, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(new TaskStepCursor(routeTask.getId(), 0)), snapshot.getNextStepCursor());
        assertFalse(snapshot.isUsingFocusedTask());
    }

    @Test
    void evaluate_focusedTaskUnknown_fallsBackToRouteCursor() {
        TaskDefinition routeTask = task("route-task").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, routeTask.getId()), routeTask);
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE).focusedTaskId("unknown").build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(Optional.of(routeTask), snapshot.getActiveTask());
        assertFalse(snapshot.isUsingFocusedTask());
    }

    @Test
    void evaluate_focusedTaskSkipped_guidesTaskAndPreservesSkippedRouteEntry() {
        TaskDefinition skipped = task("skipped").build();
        TaskDefinition pending = task("pending").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, skipped.getId(), pending.getId()), skipped, pending);
        AccountState state = AccountState.builder().skippedTaskIds(Set.of(skipped.getId())).build();
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, state).focusedTaskId(skipped.getId()).build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(Optional.of(skipped), snapshot.getActiveTask());
        assertTrue(snapshot.isUsingFocusedTask());
        assertEquals(List.of(RouteTaskStatus.SKIPPED, RouteTaskStatus.UPCOMING), statuses(snapshot));
    }

    @Test
    void evaluate_unknownRoute_rejectsRequest() {
        AutopilotEngine engine = engineWithSteps(NOTE);
        AutopilotRequest request = AutopilotRequest.builder("unknown", EMPTY_STATE).build();

        assertThrows(NoSuchElementException.class, () -> engine.evaluate(request));
    }

    @Test
    void evaluate_taskWithoutSteps_keepsTaskActiveWithoutStep() {
        TaskDefinition task = task("no-steps").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, task.getId()), task);

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE);

        assertEquals(Optional.of(task), snapshot.getActiveTask());
        assertEquals(Optional.empty(), snapshot.getActiveStep());
        assertEquals(-1, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(new TaskStepCursor("no-steps", 0)), snapshot.getNextStepCursor());
    }

    @Test
    void evaluate_withdrawItemsOnPerson_advancesToNextStep() {
        StepDefinition withdraw = StepDefinition.builder(StepType.WITHDRAW_BANK, "Withdraw axes")
                                      .items(List.of(new ItemRequirement(ItemID.BRONZE_AXE, 2)))
                                      .build();
        AutopilotEngine engine = engineWithSteps(withdraw, NOTE);
        AccountState state = AccountState.builder()
                                 .inventoryItems(Map.of(ItemID.BRONZE_AXE, 1))
                                 .equipmentItems(Map.of(ItemID.BRONZE_AXE, 1))
                                 .build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
        assertEquals(1, snapshot.getActiveStepIndex());
    }

    @Test
    void evaluate_withdrawStepMissingItem_reportsShortageOnPersonAndBankQuantity() {
        ItemRequirement coins = new ItemRequirement(ItemID.COINS, 100, "Coins");
        ItemRequirement axe = new ItemRequirement(ItemID.BRONZE_AXE, 1);
        StepDefinition withdraw =
            StepDefinition.builder(StepType.WITHDRAW_BANK, "Withdraw items").items(List.of(coins, axe)).build();
        TaskDefinition task = task("withdraw")
                                  .recommendedItems(List.of(new ItemRequirement(ItemID.TINDERBOX, 1)))
                                  .steps(List.of(withdraw))
                                  .build();
        AutopilotEngine engine = engine(route(ROUTE_ID, task.getId()), task);
        AccountState state = AccountState.builder()
                                 .inventoryItems(Map.of(ItemID.COINS, 40))
                                 .equipmentItems(Map.of(ItemID.BRONZE_AXE, 1))
                                 .bankItems(Map.of(ItemID.COINS, 500))
                                 .build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(withdraw), snapshot.getActiveStep());
        assertEquals(1, snapshot.getMissingItems().size());
        MissingItem missing = snapshot.getMissingItems().get(0);
        assertEquals(coins, missing.getRequirement());
        assertEquals(40, missing.getOwnedOnPersonQuantity());
        assertEquals(500, missing.getBankQuantity());
        assertEquals(60, missing.getMissingQuantity());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void findMissingItem_duplicateIds_returnsLargestShortageRegardlessOfOrder(boolean largerFirst) {
        ItemRequirement coins = new ItemRequirement(ItemID.COINS, 40);
        ItemRequirement moreCoins = new ItemRequirement(ItemID.COINS, 100);
        ItemRequirement axe = new ItemRequirement(ItemID.BRONZE_AXE, 1);
        List<ItemRequirement> items = largerFirst ? List.of(moreCoins, coins, axe) : List.of(coins, moreCoins, axe);
        StepDefinition withdraw = StepDefinition.builder(StepType.WITHDRAW_BANK, "Withdraw supplies").items(items).build();
        AutopilotEngine engine = engineWithSteps(withdraw);
        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE);

        Optional<MissingItem> foundCoins = snapshot.findMissingItem(ItemID.COINS);

        assertEquals(moreCoins, foundCoins.orElseThrow().getRequirement());
        assertEquals(100, foundCoins.orElseThrow().getMissingQuantity());
        assertEquals(
                axe, snapshot.findMissingItem(ItemID.BRONZE_AXE).orElseThrow().getRequirement());
        assertTrue(snapshot.findMissingItem(ItemID.SHARK).isEmpty());
    }

    @Test
    void evaluate_destinationReachedWithUnmetExplicitCompletion_keepsTravelStepActive() {
        StepDefinition travel = StepDefinition.builder(StepType.GO_TO, "Walk to the target")
            .worldPoint(DESTINATION)
            .completion(new VarbitRequirement(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, 1))
            .build();
        AutopilotEngine engine = engineWithSteps(travel, NOTE);

        AutopilotSnapshot snapshot = evaluate(engine, at(DESTINATION));

        assertEquals(Optional.of(travel), snapshot.getActiveStep());
    }

    @Test
    void evaluate_nonWithdrawStep_usesRecommendedItems() {
        ItemRequirement axes = new ItemRequirement(ItemID.BRONZE_AXE, 3);
        TaskDefinition task = task("gather")
                                  .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 5), axes))
                                  .steps(List.of(NOTE))
                                  .build();
        AutopilotEngine engine = engine(route(ROUTE_ID, task.getId()), task);
        AccountState state = AccountState.builder()
                                 .inventoryItems(Map.of(ItemID.COINS, 5, ItemID.BRONZE_AXE, 1))
                                 .equipmentItems(Map.of(ItemID.BRONZE_AXE, 1))
                                 .build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(1, snapshot.getMissingItems().size());
        MissingItem missing = snapshot.getMissingItems().get(0);
        assertEquals(axes, missing.getRequirement());
        assertEquals(2, missing.getOwnedOnPersonQuantity());
        assertEquals(0, missing.getBankQuantity());
        assertEquals(1, missing.getMissingQuantity());
    }

    @Test
    void evaluate_shopItemsAlreadyInBank_advancesToNextStep() {
        StepDefinition shop = StepDefinition.builder(StepType.BUY_SHOP, "Buy a bronze axe")
                                  .items(List.of(new ItemRequirement(ItemID.BRONZE_AXE, 1)))
                                  .npcIds(List.of(NpcID.BOB))
                                  .build();
        AutopilotEngine engine = engineWithSteps(shop, NOTE);
        AccountState state = AccountState.builder().bankItems(Map.of(ItemID.BRONZE_AXE, 1)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
    }

    @Test
    void evaluate_oneShopItemStillMissing_keepsShopStepActive() {
        StepDefinition shop =
            StepDefinition.builder(StepType.BUY_SHOP, "Buy an axe and a tinderbox")
                .items(List.of(new ItemRequirement(ItemID.BRONZE_AXE, 1), new ItemRequirement(ItemID.TINDERBOX, 1)))
                .npcIds(List.of(NpcID.BOB))
                .build();
        AutopilotEngine engine = engineWithSteps(shop, NOTE);
        AccountState state = AccountState.builder().bankItems(Map.of(ItemID.BRONZE_AXE, 1)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(shop), snapshot.getActiveStep());
    }

    @Test
    void evaluate_questFinished_advancesToNextStep() {
        Quest quest = Quest.WATERFALL_QUEST;
        StepDefinition questStep =
            StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest").quest(quest).build();
        AutopilotEngine engine = engineWithSteps(questStep, NOTE);
        AccountState state = AccountState.builder().questStates(Map.of(quest, QuestState.FINISHED)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
    }

    @Test
    void evaluate_questInProgress_keepsQuestStepActive() {
        Quest quest = Quest.WATERFALL_QUEST;
        StepDefinition questStep =
            StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest").quest(quest).build();
        AutopilotEngine engine = engineWithSteps(questStep, NOTE);
        AccountState state = AccountState.builder().questStates(Map.of(quest, QuestState.IN_PROGRESS)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(questStep), snapshot.getActiveStep());
    }

    @ParameterizedTest
    @CsvSource({"NOT_STARTED,true,true", "IN_PROGRESS,true,false", "FINISHED,false,true"})
    void evaluate_questState_controlsQuestStartGuidance(QuestState questState, boolean questActive, boolean guided) {
        StepDefinition questStep = StepDefinition.builder(StepType.DO_QUEST, "Start Waterfall Quest")
            .quest(Quest.WATERFALL_QUEST).worldPoint(DESTINATION)
            .npcIds(List.of(NpcID.HANS)).objectIds(List.of(ObjectID.WELL)).build();
        StepDefinition next = StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to Hans")
            .worldPoint(DESTINATION).npcIds(List.of(NpcID.HANS)).objectIds(List.of(ObjectID.WELL)).build();
        AutopilotEngine engine = engineWithSteps(questStep, next);
        AccountState state = AccountState.builder().questStates(Map.of(Quest.WATERFALL_QUEST, questState)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(questActive ? questStep : next), snapshot.getActiveStep());
        assertEquals(!guided, snapshot.isGuidanceYieldedToQuestHelper());
        assertEquals(guided ? Optional.of(DESTINATION) : Optional.empty(), snapshot.getNavigationTarget());
        assertEquals(guided ? Set.of(NpcID.HANS) : Set.of(), snapshot.getHighlightNpcIds());
        assertEquals(guided ? Set.of(ObjectID.WELL) : Set.of(), snapshot.getHighlightObjectIds());
    }

    @Test
    void evaluate_notStartedQuestWithNpcOnly_activatesGoToStartAndNpcHighlight() {
        StepDefinition questStep = StepDefinition.builder(StepType.DO_QUEST, "Start quest")
            .quest(Quest.WATERFALL_QUEST).npcIds(List.of(NpcID.HANS)).build();
        AutopilotSnapshot snapshot = evaluate(engineWithSteps(questStep), AccountState.builder().build());

        assertEquals(QuestHandoffMode.GO_TO_START, snapshot.getQuestHandoffMode());
        assertEquals(Set.of(NpcID.HANS), snapshot.getHighlightNpcIds());
        assertEquals(Optional.empty(), snapshot.getNavigationTarget());
    }

    @Test
    void evaluate_notStartedQuestWithObjectOnly_activatesGoToStartAndObjectHighlight() {
        StepDefinition questStep = StepDefinition.builder(StepType.DO_QUEST, "Start quest")
            .quest(Quest.WATERFALL_QUEST).objectIds(List.of(ObjectID.WELL)).build();
        AutopilotSnapshot snapshot = evaluate(engineWithSteps(questStep), AccountState.builder().build());

        assertEquals(QuestHandoffMode.GO_TO_START, snapshot.getQuestHandoffMode());
        assertEquals(Set.of(ObjectID.WELL), snapshot.getHighlightObjectIds());
        assertEquals(Optional.empty(), snapshot.getNavigationTarget());
    }

    @Test
    void evaluate_notStartedQuestWithoutStartMetadata_usesInProgressHandoff() {
        StepDefinition questStep = StepDefinition.builder(StepType.DO_QUEST, "Start quest")
            .quest(Quest.WATERFALL_QUEST).build();
        AutopilotSnapshot snapshot = evaluate(engineWithSteps(questStep), AccountState.builder().build());

        assertEquals(QuestHandoffMode.IN_PROGRESS_HANDOFF, snapshot.getQuestHandoffMode());
    }

    @Test
    void evaluate_skillAtTarget_advancesToNextStep() {
        StepDefinition training =
            StepDefinition.builder(StepType.SKILL_UNTIL, "Train Mining").skill(Skill.MINING).targetLevel(10).build();
        AutopilotEngine engine = engineWithSteps(training, NOTE);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.MINING, 10)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
    }

    @Test
    void evaluate_skillOneLevelBelowTarget_keepsTrainingStepActive() {
        StepDefinition training = StepDefinition.builder(StepType.SKILL_UNTIL, "Train Mining")
            .skill(Skill.MINING)
            .targetLevel(10)
            .build();
        AutopilotEngine engine = engineWithSteps(training, NOTE);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.MINING, 9)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(training), snapshot.getActiveStep());
        assertEquals(0, snapshot.getActiveStepIndex());
    }

    @Test
    void evaluate_destinationAtRadiusOnSamePlane_advancesToNextStep() {
        AutopilotEngine engine = engineWithSteps(travelStep(2), NOTE);
        AccountState state = AccountState.builder().playerLocation(new WorldLocation(3202, 3202, 0)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
        assertEquals(Optional.empty(), snapshot.getNavigationTarget());
    }

    @Test
    void evaluate_destinationOutsideRadius_keepsNavigationTarget() {
        StepDefinition travel = travelStep(2);
        AutopilotEngine engine = engineWithSteps(travel, NOTE);
        AccountState state = AccountState.builder().playerLocation(new WorldLocation(3203, 3200, 0)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(travel), snapshot.getActiveStep());
        assertEquals(Optional.of(DESTINATION), snapshot.getNavigationTarget());
    }

    @ParameterizedTest(name = "{0} keeps the travel step active")
    @MethodSource("locationsThatCannotCompleteTravel")
    void evaluate_destinationUnconfirmed_keepsTravelStep(String scenario, AccountState state) {
        StepDefinition travel = travelStep(Integer.MAX_VALUE);
        AutopilotEngine engine = engineWithSteps(travel, NOTE);

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(travel), snapshot.getActiveStep());
    }

    private static Stream<Arguments> locationsThatCannotCompleteTravel() {
        return Stream.of(
            Arguments.of("same tile on a different plane", at(new WorldLocation(3200, 3200, 1))),
            Arguments.of("unknown player location", EMPTY_STATE));
    }

    @Test
    void evaluate_consecutiveTravelSteps_carriesForwardEachDestination() {
        WorldLocation secondDestination = new WorldLocation(3210, 3200, 0);
        StepDefinition first = travelStep(0);
        StepDefinition second = StepDefinition.builder(StepType.GO_TO, "Go to the second destination")
            .worldPoint(secondDestination)
            .build();
        AutopilotEngine engine = engineWithSteps(first, second, NOTE);

        AutopilotSnapshot start = evaluate(engine, EMPTY_STATE);
        AutopilotSnapshot reachedFirst = evaluate(engine, at(DESTINATION), start.getNextStepCursor());
        AutopilotSnapshot reachedSecond = evaluate(engine, at(secondDestination), reachedFirst.getNextStepCursor());

        assertEquals(Optional.of(first), start.getActiveStep());
        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 0)), start.getNextStepCursor());
        assertEquals(Optional.of(second), reachedFirst.getActiveStep());
        assertEquals(1, reachedFirst.getActiveStepIndex());
        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 1)), reachedFirst.getNextStepCursor());
        assertEquals(Optional.of(NOTE), reachedSecond.getActiveStep());
        assertEquals(2, reachedSecond.getActiveStepIndex());
        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 2)), reachedSecond.getNextStepCursor());
    }

    @Test
    void evaluate_clearedCursor_rewindsToFirstIncompleteStep() {
        StepDefinition first = travelStep(0);
        AutopilotEngine engine = engineWithSteps(first, NOTE);
        AutopilotSnapshot arrived = evaluate(engine, at(DESTINATION));
        AccountState movedAway = at(new WorldLocation(3210, 3200, 0));

        AutopilotSnapshot rewind = evaluate(engine, movedAway, Optional.empty());

        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 1)), arrived.getNextStepCursor());
        assertEquals(Optional.of(first), rewind.getActiveStep());
        assertEquals(0, rewind.getActiveStepIndex());
        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 0)), rewind.getNextStepCursor());
    }

    @Test
    void evaluate_cursorPointsToTalkStep_keepsStepAndExposesNpcTarget() {
        StepDefinition talk = StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to Hans")
                                  .npcIds(List.of(NpcID.HANS))
                                  .worldPoint(DESTINATION)
                                  .build();
        AutopilotEngine engine = engineWithSteps(NOTE, talk, NOTE);

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE, Optional.of(new TaskStepCursor(TASK_ID, 1)));

        assertEquals(1, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(talk), snapshot.getActiveStep());
        assertEquals(Optional.of(DESTINATION), snapshot.getNavigationTarget());
        assertEquals(Set.of(NpcID.HANS), snapshot.getHighlightNpcIds());
        assertTrue(snapshot.getHighlightObjectIds().isEmpty());
    }

    @Test
    void evaluate_cursorPointsToInteraction_exposesObjectTarget() {
        StepDefinition interact = StepDefinition.builder(StepType.INTERACT_OBJECT, "Inspect the well")
                                      .objectIds(List.of(ObjectID.WELL))
                                      .build();
        AutopilotEngine engine = engineWithSteps(NOTE, interact);

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE, Optional.of(new TaskStepCursor(TASK_ID, 1)));

        assertEquals(1, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(interact), snapshot.getActiveStep());
        assertEquals(Set.of(ObjectID.WELL), snapshot.getHighlightObjectIds());
        assertTrue(snapshot.getHighlightNpcIds().isEmpty());
    }

    @Test
    void evaluate_noteWithoutCursor_staysActive() {
        AutopilotEngine engine = engineWithSteps(NOTE, travelStep(0));

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE);

        assertEquals(0, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
    }

    @Test
    void evaluate_allStepsAutoCompleted_clearsStepGuidanceWhileTaskRemainsActive() {
        StepDefinition withdraw = StepDefinition.builder(StepType.WITHDRAW_BANK, "Withdraw coins")
                                      .items(List.of(new ItemRequirement(ItemID.COINS, 5)))
                                      .build();
        AutopilotEngine engine = engineWithSteps(travelStep(0), withdraw);
        AccountState state = AccountState.builder()
                                 .playerLocation(DESTINATION)
                                 .inventoryItems(Map.of(ItemID.COINS, Integer.MAX_VALUE))
                                 .equipmentItems(Map.of(ItemID.COINS, 1))
                                 .build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertTrue(snapshot.getActiveTask().isPresent());
        assertEquals(Optional.empty(), snapshot.getActiveStep());
        assertEquals(-1, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 2)), snapshot.getNextStepCursor());
        assertEquals(Optional.empty(), snapshot.getNavigationTarget());
        assertTrue(snapshot.getHighlightNpcIds().isEmpty());
        assertTrue(snapshot.getHighlightObjectIds().isEmpty());
        assertTrue(snapshot.getMissingItems().isEmpty());
    }

    @Test
    void evaluate_endCursor_preservesAutoCompletedStepsAfterLeavingDestination() {
        AutopilotEngine engine = engineWithSteps(travelStep(0));
        AutopilotSnapshot arrived = evaluate(engine, at(DESTINATION));
        AccountState movedAway = at(new WorldLocation(3210, 3200, 0));

        AutopilotSnapshot snapshot = evaluate(engine, movedAway, arrived.getNextStepCursor());

        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 1)), arrived.getNextStepCursor());
        assertEquals(arrived.getActiveTask(), snapshot.getActiveTask());
        assertEquals(Optional.empty(), snapshot.getActiveStep());
        assertEquals(-1, snapshot.getActiveStepIndex());
        assertEquals(arrived.getNextStepCursor(), snapshot.getNextStepCursor());
    }

    @ParameterizedTest
    @CsvSource({
        "0, 0, ACTIVE, 1",
        "1, 0, ACTIVE, 2",
        "1, 1, COMPLETED, -1"
    })
    void evaluate_ardougneDiaryProgress_advancesToClaimStepBeforeCompletingTask(
        int diaryValue,
        int rewardValue,
        RouteTaskStatus expectedCloakStatus,
        int expectedStepIndex) {
        String cloakTaskId = "unlock_ardougne_cloak_1";
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());
        RouteDefinition route = catalog.findRoute("bruhsailer").orElseThrow();
        AutopilotEngine engine = new AutopilotEngine(catalog, new RequirementEvaluator(catalog));
        int cloakPosition = route.getOrderedTaskIds().indexOf(cloakTaskId);
        AccountState state = AccountState.builder()
            .skippedTaskIds(Set.copyOf(route.getOrderedTaskIds().subList(0, cloakPosition)))
            .varbits(Map.of(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, diaryValue, VarbitID.ARDOUGNE_EASY_REWARD, rewardValue))
            .build();
        AutopilotRequest request = AutopilotRequest.builder(route.getId(), state)
            .stepCursor(Optional.of(new TaskStepCursor(cloakTaskId, 1)))
            .build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        boolean cloakActive = expectedCloakStatus == RouteTaskStatus.ACTIVE;
        assertEquals(route.getOrderedTaskIds().get(cloakActive ? cloakPosition : cloakPosition + 1),
            snapshot.getActiveTask().orElseThrow().getId());
        RouteTaskEntry cloak = snapshot.getRouteEntries().stream()
            .filter(entry -> entry.getTask().getId().equals(cloakTaskId))
            .findFirst()
            .orElseThrow();
        assertEquals(expectedCloakStatus, cloak.getStatus());
        if (!cloakActive) {
            assertFalse(snapshot.getHighlightNpcIds().contains(NpcID.ARDY_TWOPINTS_DIARY));
            assertFalse(snapshot.getNavigationTarget().filter(new WorldLocation(2574, 3323, 0)::equals).isPresent());
            return;
        }

        boolean claimStep = expectedStepIndex == 2;
        assertEquals(claimStep ? Set.of(NpcID.ARDY_TWOPINTS_DIARY) : Set.of(), snapshot.getHighlightNpcIds());
        assertEquals(claimStep ? Optional.of(new WorldLocation(2574, 3323, 0)) : Optional.empty(),
            snapshot.getNavigationTarget());
        assertEquals(expectedStepIndex, snapshot.getActiveStepIndex());
    }

    @Test
    void evaluate_cursorBeyondStepCount_resumesAtLastStep() {
        StepDefinition claim = StepDefinition.builder(StepType.TALK_TO_NPC, "Claim cloak")
            .npcIds(List.of(NpcID.ARDY_TWOPINTS_DIARY))
            .build();
        AutopilotEngine engine = engineWithSteps(NOTE, NOTE, claim);

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE, Optional.of(new TaskStepCursor(TASK_ID, 10)));

        assertEquals(Optional.of(claim), snapshot.getActiveStep());
        assertEquals(2, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(new TaskStepCursor(TASK_ID, 2)), snapshot.getNextStepCursor());
        assertEquals(Set.of(NpcID.ARDY_TWOPINTS_DIARY), snapshot.getHighlightNpcIds());
    }

    @Test
    void constructor_negativeStepIndex_rejectsCursor() {
        assertThrows(IllegalArgumentException.class, () -> new TaskStepCursor("task", -1));
    }

    @Test
    void constructor_nullTaskId_rejectsCursor() {
        assertThrows(NullPointerException.class, () -> new TaskStepCursor(null, 0));
    }

    @Test
    void stepCursor_nullOptional_rejectsRequest() {
        AutopilotRequest.Builder builder = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE);

        assertThrows(NullPointerException.class, () -> builder.stepCursor(null));
    }

    private static List<RouteTaskStatus> statuses(AutopilotSnapshot snapshot) {
        return snapshot.getRouteEntries().stream().map(RouteTaskEntry::getStatus).collect(Collectors.toList());
    }

    private static AutopilotSnapshot evaluate(AutopilotEngine engine, AccountState state) {
        return evaluate(engine, state, Optional.empty());
    }

    private static AutopilotSnapshot evaluate(
        AutopilotEngine engine,
        AccountState state,
        Optional<TaskStepCursor> cursor) {
        return engine.evaluate(AutopilotRequest.builder(ROUTE_ID, state).stepCursor(cursor).build());
    }

    private static AccountState at(WorldLocation location) {
        return AccountState.builder().playerLocation(location).build();
    }

    private static AutopilotEngine engineWithSteps(StepDefinition... steps) {
        TaskDefinition task = task(TASK_ID).steps(List.of(steps)).build();
        return engine(route(ROUTE_ID, task.getId()), task);
    }

    private static AutopilotEngine engine(RouteDefinition route, TaskDefinition... tasks) {
        GuideCatalog catalog = GuideRepository.of(List.of(tasks), List.of(route));
        return new AutopilotEngine(catalog, new RequirementEvaluator(catalog));
    }

    private static StepDefinition travelStep(int radius) {
        return StepDefinition.builder(StepType.GO_TO, "Go to the destination")
            .worldPoint(DESTINATION)
            .radius(radius)
            .build();
    }
}
