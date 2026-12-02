package com.ironmanautopilot.engine;

import static com.ironmanautopilot.engine.EngineFixtures.route;
import static com.ironmanautopilot.engine.EngineFixtures.task;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.Test;

public final class AutopilotEngineTest {
    private static final String ROUTE_ID = "test-route";
    private static final AccountState EMPTY_STATE = AccountState.builder().build();
    private static final WorldLocation DESTINATION = new WorldLocation(3200, 3200, 0);
    private static final StepDefinition NOTE = StepDefinition.builder(StepType.NOTE, "Check off the task").build();

    @Test
    public void evaluate_routeWithCompletedAndSkippedTasks_selectsFirstPendingTask() {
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
                RouteTaskStatus.COMPLETED, RouteTaskStatus.SKIPPED, RouteTaskStatus.ACTIVE, RouteTaskStatus.UPCOMING),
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
    public void evaluate_allRouteTasksFinishedOrSkipped_completesRoute() {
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
        assertEquals(-1, snapshot.getActiveStepIndex());
        assertTrue(snapshot.getMissingItems().isEmpty());
    }

    @Test
    public void evaluate_focusedTaskLaterInRoute_setsItsEntryActive() {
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
    public void evaluate_focusedTaskOutsideCompletedRoute_routeRemainsCompleted() {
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
    public void evaluate_focusedTaskCompleted_fallsBackToRouteCursor() {
        TaskDefinition routeTask = task("route-task").build();
        TaskDefinition focused = task("focused").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, routeTask.getId()), routeTask, focused);
        AccountState state = AccountState.builder().manualCompletedTaskIds(Set.of(focused.getId())).build();
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, state).focusedTaskId(focused.getId()).build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(Optional.of(routeTask), snapshot.getActiveTask());
        assertFalse(snapshot.isUsingFocusedTask());
    }

    @Test
    public void evaluate_focusedTaskUnknown_fallsBackToRouteCursor() {
        TaskDefinition routeTask = task("route-task").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, routeTask.getId()), routeTask);
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE).focusedTaskId("unknown").build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(Optional.of(routeTask), snapshot.getActiveTask());
        assertFalse(snapshot.isUsingFocusedTask());
    }

    @Test
    public void evaluate_focusedTaskSkipped_guidesTaskAndPreservesSkippedRouteEntry() {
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

    @Test(expected = NoSuchElementException.class)
    public void evaluate_unknownRoute_rejectsRequest() {
        AutopilotEngine engine = engineWithSteps(NOTE);
        AutopilotRequest request = AutopilotRequest.builder("unknown", EMPTY_STATE).build();

        engine.evaluate(request);
    }

    @Test
    public void evaluate_taskWithoutSteps_keepsTaskActiveWithoutStep() {
        TaskDefinition task = task("no-steps").build();
        AutopilotEngine engine = engine(route(ROUTE_ID, task.getId()), task);

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE);

        assertEquals(Optional.of(task), snapshot.getActiveTask());
        assertEquals(Optional.empty(), snapshot.getActiveStep());
        assertEquals(-1, snapshot.getActiveStepIndex());
    }

    @Test
    public void evaluate_withdrawItemsOnPerson_advancesToNextStep() {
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
    public void evaluate_withdrawStepMissingItem_reportsShortageOnPersonAndBankQuantity() {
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

    @Test
    public void evaluate_nonWithdrawStep_usesRecommendedItems() {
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
    public void evaluate_shopItemsAlreadyInBank_advancesToNextStep() {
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
    public void evaluate_oneShopItemStillMissing_keepsShopStepActive() {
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
    public void evaluate_questFinished_advancesToNextStep() {
        Quest quest = Quest.WATERFALL_QUEST;
        StepDefinition questStep =
            StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest").quest(quest).build();
        AutopilotEngine engine = engineWithSteps(questStep, NOTE);
        AccountState state = AccountState.builder().questStates(Map.of(quest, QuestState.FINISHED)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
    }

    @Test
    public void evaluate_questInProgress_keepsQuestStepActive() {
        Quest quest = Quest.WATERFALL_QUEST;
        StepDefinition questStep =
            StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest").quest(quest).build();
        AutopilotEngine engine = engineWithSteps(questStep, NOTE);
        AccountState state = AccountState.builder().questStates(Map.of(quest, QuestState.IN_PROGRESS)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(questStep), snapshot.getActiveStep());
    }

    @Test
    public void evaluate_skillAtTarget_advancesToNextStep() {
        StepDefinition training =
            StepDefinition.builder(StepType.SKILL_UNTIL, "Train Mining").skill(Skill.MINING).targetLevel(10).build();
        AutopilotEngine engine = engineWithSteps(training, NOTE);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.MINING, 10)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
    }

    @Test
    public void evaluate_destinationAtRadiusOnSamePlane_advancesToNextStep() {
        AutopilotEngine engine = engineWithSteps(travelStep(2), NOTE);
        AccountState state = AccountState.builder().playerLocation(new WorldLocation(3202, 3202, 0)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
        assertEquals(Optional.empty(), snapshot.getNavigationTarget());
    }

    @Test
    public void evaluate_destinationOutsideRadius_keepsNavigationTarget() {
        StepDefinition travel = travelStep(2);
        AutopilotEngine engine = engineWithSteps(travel, NOTE);
        AccountState state = AccountState.builder().playerLocation(new WorldLocation(3203, 3200, 0)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(travel), snapshot.getActiveStep());
        assertEquals(Optional.of(DESTINATION), snapshot.getNavigationTarget());
    }

    @Test
    public void evaluate_destinationOnDifferentPlane_keepsTravelStep() {
        StepDefinition travel = travelStep(Integer.MAX_VALUE);
        AutopilotEngine engine = engineWithSteps(travel, NOTE);
        AccountState state = AccountState.builder().playerLocation(new WorldLocation(3200, 3200, 1)).build();

        AutopilotSnapshot snapshot = evaluate(engine, state);

        assertEquals(Optional.of(travel), snapshot.getActiveStep());
    }

    @Test
    public void evaluate_playerLocationUnknown_keepsTravelStep() {
        StepDefinition travel = travelStep(2);
        AutopilotEngine engine = engineWithSteps(travel, NOTE);

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE);

        assertEquals(Optional.of(travel), snapshot.getActiveStep());
    }

    @Test
    public void evaluate_manualOffsetReachesTalkStep_keepsStepAndExposesNpcTarget() {
        StepDefinition talk = StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to Hans")
                                  .npcIds(List.of(NpcID.HANS))
                                  .worldPoint(DESTINATION)
                                  .build();
        AutopilotEngine engine = engineWithSteps(NOTE, talk, NOTE);
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE).manualStepOffset(1).build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(1, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(talk), snapshot.getActiveStep());
        assertEquals(Optional.of(DESTINATION), snapshot.getNavigationTarget());
        assertEquals(List.of(NpcID.HANS), snapshot.getHighlightNpcIds());
        assertTrue(snapshot.getHighlightObjectIds().isEmpty());
    }

    @Test
    public void evaluate_manualOffsetPastFinalStep_clampsToInteractionAndExposesObjectTarget() {
        StepDefinition interact = StepDefinition.builder(StepType.INTERACT_OBJECT, "Inspect the well")
                                      .objectIds(List.of(ObjectID.WELL))
                                      .build();
        AutopilotEngine engine = engineWithSteps(NOTE, interact);
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE).manualStepOffset(10).build();

        AutopilotSnapshot snapshot = engine.evaluate(request);

        assertEquals(1, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(interact), snapshot.getActiveStep());
        assertEquals(List.of(ObjectID.WELL), snapshot.getHighlightObjectIds());
        assertTrue(snapshot.getHighlightNpcIds().isEmpty());
    }

    @Test
    public void evaluate_noteWithoutManualOffset_staysActive() {
        AutopilotEngine engine = engineWithSteps(NOTE, travelStep(0));

        AutopilotSnapshot snapshot = evaluate(engine, EMPTY_STATE);

        assertEquals(0, snapshot.getActiveStepIndex());
        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
    }

    @Test
    public void evaluate_allStepsAutoCompleted_clearsStepGuidanceWhileTaskRemainsActive() {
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
        assertEquals(Optional.empty(), snapshot.getNavigationTarget());
        assertTrue(snapshot.getHighlightNpcIds().isEmpty());
        assertTrue(snapshot.getHighlightObjectIds().isEmpty());
        assertTrue(snapshot.getMissingItems().isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void manualStepOffset_negativeValue_rejectsOffset() {
        AutopilotRequest.Builder builder = AutopilotRequest.builder(ROUTE_ID, EMPTY_STATE);

        builder.manualStepOffset(-1);
    }

    private static List<RouteTaskStatus> statuses(AutopilotSnapshot snapshot) {
        return snapshot.getRouteEntries().stream().map(RouteTaskEntry::getStatus).collect(Collectors.toList());
    }

    private static AutopilotSnapshot evaluate(AutopilotEngine engine, AccountState state) {
        return engine.evaluate(AutopilotRequest.builder(ROUTE_ID, state).build());
    }

    private static AutopilotEngine engineWithSteps(StepDefinition... steps) {
        TaskDefinition task = task("task").steps(List.of(steps)).build();
        return engine(route(ROUTE_ID, task.getId()), task);
    }

    private static AutopilotEngine engine(RouteDefinition route, TaskDefinition... tasks) {
        GuideRepository repository = GuideRepository.of(List.of(tasks), List.of(route));
        return new AutopilotEngine(repository, new RequirementEvaluator(repository));
    }

    private static StepDefinition travelStep(int radius) {
        return StepDefinition.builder(StepType.GO_TO, "Go to the destination")
            .worldPoint(DESTINATION)
            .radius(radius)
            .build();
    }
}
