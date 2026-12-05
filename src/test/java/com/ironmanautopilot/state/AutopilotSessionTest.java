package com.ironmanautopilot.state;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.WorldLocation;

import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarbitID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class AutopilotSessionTest {
    private static final String PRIMARY_ROUTE = "first";
    private static final String SECONDARY_ROUTE = "second";
    private static final String PRIMARY_TASK = "primary";
    private static final String SECONDARY_TASK = "secondary";
    private static final String SUGGESTED_TASK = "suggested";
    private static final WorldLocation DESTINATION = new WorldLocation(3200, 3200, 0);
    private static final StepDefinition GO_TO =
            StepDefinition.builder(StepType.GO_TO, "Walk to the target")
                    .worldPoint(DESTINATION)
                    .build();
    private static final StepDefinition NOTE =
            StepDefinition.builder(StepType.NOTE, "Check the supplies").build();
    private static final Clock CLOCK = Clock.fixed(Instant.ofEpochSecond(10), ZoneOffset.UTC);

    private final FakeClientStateReader client = new FakeClientStateReader();
    private final RecordingNavigationTargets navigation = new RecordingNavigationTargets();
    private final Gson gson = new GsonBuilder().create();
    private final InMemoryProfileStorage storage = new InMemoryProfileStorage();
    private final TaskOverrideStore overrides = new TaskOverrideStore(storage, gson);
    private final AutopilotSession session = createSession(catalog());

    @Test
    void onLoggedIn_firstLogin_publishesUnsyncedViewOnce() {
        List<SessionViewSnapshot> views = new ArrayList<>();
        session.addListener(views::add);

        session.onLoggedIn();
        session.onLoggedIn();

        assertEquals(List.of(session.getViewSnapshot()), views);
        assertTrue(views.get(0).isLoggedIn());
        assertFalse(views.get(0).isAccountSynced());
        assertTrue(views.get(0).getAutopilotSnapshot().isEmpty());
    }

    @Test
    void onGameTick_changedAccount_publishesMatchingRouteAndAccountOnce() {
        List<SessionViewSnapshot> views = new ArrayList<>();
        session.addListener(views::add);
        loginAndSync();
        client.location = Optional.of(DESTINATION);

        session.onGameTick();
        session.onGameTick();

        assertEquals(3, views.size());
        assertTrue(views.get(1).isAccountSynced());
        assertSame(session.getViewSnapshot(), views.get(2));
        assertEquals(Optional.of(GO_TO), views.get(1).getAutopilotSnapshot().orElseThrow().getActiveStep());
        assertEquals(Optional.of(NOTE), views.get(2).getAutopilotSnapshot().orElseThrow().getActiveStep());
        assertEquals(Optional.empty(), views.get(1).getAccountState().getPlayerLocation());
        assertEquals(Optional.of(DESTINATION), views.get(2).getAccountState().getPlayerLocation());
    }

    @Test
    void advanceStep_listenerRemoved_updatesViewWithoutNotifyingRemovedListener() {
        List<SessionViewSnapshot> views = new ArrayList<>();
        Consumer<SessionViewSnapshot> listener = views::add;
        session.addListener(listener);
        session.addListener(listener);
        loginAndSync();
        session.removeListener(listener);

        session.advanceStep(PRIMARY_TASK, 0);

        assertEquals(2, views.size());
        assertEquals(Optional.of(NOTE), session.getViewSnapshot().getAutopilotSnapshot().orElseThrow().getActiveStep());
    }

    @Test
    void publishViewSnapshot_listenerThrows_stillDeliversToNextListener() {
        List<SessionViewSnapshot> views = new ArrayList<>();
        session.addListener(view -> {
            throw new IllegalStateException("Listener failed");
        });
        session.addListener(views::add);

        session.onLoggedIn();

        assertEquals(List.of(session.getViewSnapshot()), views);
    }

    @Test
    void publishViewSnapshot_navigationThrows_stillDeliversSyncedSnapshot() {
        List<SessionViewSnapshot> views = new ArrayList<>();
        session.configure(PRIMARY_ROUTE, true);
        session.onLoggedIn();
        session.addListener(views::add);
        navigation.publishFailure = new IllegalStateException("Navigation sink failed");

        IllegalStateException thrown = assertThrows(IllegalStateException.class, session::onGameTick);

        assertSame(navigation.publishFailure, thrown);
        assertEquals(List.of(session.getViewSnapshot()), views);
        assertTrue(views.get(0).isAccountSynced());
        assertEquals(Optional.of(GO_TO), views.get(0).getAutopilotSnapshot().orElseThrow().getActiveStep());
    }

    @ParameterizedTest
    @MethodSource("sessionStops")
    void stopSession_loggedIn_publishesOfflineViewOnce(Consumer<AutopilotSession> stop) {
        loginAndSync();
        List<SessionViewSnapshot> views = new ArrayList<>();
        session.addListener(views::add);

        stop.accept(session);
        stop.accept(session);

        assertEquals(List.of(session.getViewSnapshot()), views);
        assertFalse(views.get(0).isLoggedIn());
        assertFalse(views.get(0).isAccountSynced());
        assertTrue(views.get(0).getAutopilotSnapshot().isEmpty());
        assertFalse(views.get(0).getAccountState().hasBankSnapshot());
    }

    @Test
    void setGuidancePaused_activeTarget_clearsAndRestoresWithoutReevaluating() {
        loginAndSync();
        AutopilotSnapshot initial = snapshot(session);
        List<SessionViewSnapshot> views = new ArrayList<>();
        session.addListener(views::add);

        session.setGuidancePaused(true);
        session.setGuidancePaused(true);

        assertTrue(session.isGuidancePaused());
        assertEquals(1, navigation.clearCalls);
        assertEquals(List.of(DESTINATION), navigation.targets);
        assertEquals(List.of(session.getViewSnapshot()), views);
        assertTrue(views.get(0).isGuidancePaused());
        assertSame(initial, snapshot(session));

        session.setGuidancePaused(false);

        assertFalse(session.isGuidancePaused());
        assertFalse(views.get(1).isGuidancePaused());
        assertSame(initial, snapshot(session));
        assertEquals(List.of(DESTINATION, DESTINATION), navigation.targets);
    }

    @Test
    void onGameTick_pausedGuidance_keepsTrackingAndAdvancingWithoutPublishingTargets() {
        loginAndSync();
        session.setGuidancePaused(true);
        client.location = Optional.of(DESTINATION);

        session.onGameTick();

        assertEquals(Optional.of(DESTINATION), session.getCurrentAccountState().getPlayerLocation());
        assertEquals(Optional.of(NOTE), snapshot(session).getActiveStep());
        assertTrue(session.getViewSnapshot().isGuidancePaused());
        session.markTaskCompleted(PRIMARY_TASK);
        assertEquals(SECONDARY_TASK, activeTaskId());
        assertTrue(session.getCurrentAccountState().isManuallyCompleted(PRIMARY_TASK));
        assertEquals(List.of(DESTINATION), navigation.targets);
    }

    @Test
    void onTargetConsumerAvailable_pausedGuidance_doesNotReplayUntilResumed() {
        loginAndSync();
        session.setGuidancePaused(true);
        session.onTargetConsumerUnavailable();

        session.onTargetConsumerAvailable();
        session.configure(PRIMARY_ROUTE, false);
        session.configure(PRIMARY_ROUTE, true);
        session.onGameTick();

        assertEquals(List.of(DESTINATION), navigation.targets);
        session.setGuidancePaused(false);
        assertEquals(List.of(DESTINATION, DESTINATION), navigation.targets);
    }

    @Test
    void onGameTick_pausedDuringInitialSync_publishesAccountWithoutTarget() {
        session.configure(PRIMARY_ROUTE, true);
        session.onLoggedIn();
        session.setGuidancePaused(true);

        session.onGameTick();

        assertTrue(session.getViewSnapshot().isAccountSynced());
        assertTrue(session.getViewSnapshot().isGuidancePaused());
        assertEquals(Optional.of(GO_TO), snapshot(session).getActiveStep());
        assertTrue(navigation.targets.isEmpty());
    }

    @Test
    void setGuidancePaused_resumingWithInteropDisabled_doesNotPublishTarget() {
        loginAndSync();
        session.setGuidancePaused(true);
        session.configure(PRIMARY_ROUTE, false);

        session.setGuidancePaused(false);

        assertFalse(session.isGuidancePaused());
        assertEquals(List.of(DESTINATION), navigation.targets);
    }

    @Test
    void shutDown_pausedOfflineSession_resetsPauseState() {
        loginAndSync();
        session.setGuidancePaused(true);
        session.onLoggedOut();

        session.shutDown();

        assertFalse(session.isGuidancePaused());
        assertFalse(session.getViewSnapshot().isGuidancePaused());
        assertEquals(SessionPhase.OFFLINE, session.getViewSnapshot().getPhase());
    }

    @Test
    void onGameTick_afterLogin_publishesSnapshotAndPath() {
        session.configure(PRIMARY_ROUTE, true);
        session.onLoggedIn();
        assertTrue(session.getLatestSnapshot().isEmpty());

        session.onGameTick();

        assertEquals(Optional.of(GO_TO), snapshot(session).getActiveStep());
        assertEquals(List.of(DESTINATION), navigation.targets);
    }

    @Test
    void configure_beforeInitialAccountSync_leavesSnapshotEmpty() {
        client.loggedIn = false;
        session.onLoggedIn();
        session.onGameTick();

        session.configure(PRIMARY_ROUTE, true);

        assertTrue(session.getLatestSnapshot().isEmpty());
        assertTrue(navigation.targets.isEmpty());
    }

    @Test
    void onGameTick_accountUnchanged_reusesPublishedSnapshot() {
        loginAndSync();
        AutopilotSnapshot before = snapshot(session);

        session.onGameTick();

        assertSame(before, snapshot(session));
        assertEquals(List.of(DESTINATION), navigation.targets);
    }

    @Test
    void onGameTick_afterLeavingCompletedDestination_keepsAdvancedCursor() {
        loginAndSync();
        client.location = Optional.of(DESTINATION);
        session.onGameTick();
        client.location = Optional.empty();

        session.onGameTick();

        assertEquals(Optional.of(NOTE), snapshot(session).getActiveStep());
        assertEquals(List.of(DESTINATION), navigation.targets);
        assertEquals(2, navigation.clearCalls);
    }

    @Test
    void onLoggedIn_afterRegionLoading_preservesCursorAndFocus() {
        client.location = Optional.of(new WorldLocation(3210, 3210, 0));
        loginAndSync();
        session.focusTask(SUGGESTED_TASK);
        session.advanceStep(SUGGESTED_TASK, 0);
        AccountState liveState = session.getCurrentAccountState();
        AutopilotSnapshot before = snapshot(session);

        session.onLoggedIn();

        assertSame(liveState, session.getCurrentAccountState());
        assertSame(before, snapshot(session));

        WorldLocation nextLocation = new WorldLocation(3211, 3210, 0);
        client.location = Optional.of(nextLocation);
        session.onGameTick();

        AutopilotSnapshot after = snapshot(session);
        assertNotSame(before, after);
        assertEquals(Optional.of(nextLocation), session.getCurrentAccountState().getPlayerLocation());
        assertTrue(after.isUsingFocusedTask());
        assertEquals(SUGGESTED_TASK, activeTaskId());
        assertEquals(before.getNextStepCursor(), after.getNextStepCursor());
        assertTrue(after.getActiveStep().isEmpty());
    }

    @Test
    void focusTask_unknownTask_returnsToRoute() {
        loginAndSync();
        session.focusTask(SUGGESTED_TASK);

        session.focusTask("unknown");

        assertEquals(PRIMARY_TASK, activeTaskId());
        assertFalse(snapshot(session).isUsingFocusedTask());
    }

    @Test
    void clearFocusedTask_duringSuggestion_returnsToRoute() {
        loginAndSync();
        session.focusTask(SUGGESTED_TASK);

        session.clearFocusedTask();

        assertEquals(PRIMARY_TASK, activeTaskId());
        assertFalse(snapshot(session).isUsingFocusedTask());
    }

    @Test
    void markTaskCompleted_focusedSuggestion_clearsFocusPermanently() {
        loginAndSync();
        session.focusTask(SUGGESTED_TASK);

        session.markTaskCompleted(SUGGESTED_TASK);

        assertEquals(PRIMARY_TASK, activeTaskId());
        assertFalse(snapshot(session).isUsingFocusedTask());
        assertTrue(session.getCurrentAccountState().isManuallyCompleted(SUGGESTED_TASK));
        session.unmarkTaskCompleted(SUGGESTED_TASK);
        assertEquals(PRIMARY_TASK, activeTaskId());
    }

    @Test
    void markTaskCompleted_focusedRepeatableTask_doesNotSaveAnOverride() {
        TaskDefinition repeatable = task(SUGGESTED_TASK).repeatable(true)
            .completion(new VarbitRequirement(VarbitID.ZAFF_LAST_CLAIMED, 1))
            .steps(List.of(NOTE))
            .build();
        GuideCatalog catalog = GuideCatalog.of(
            List.of(task(PRIMARY_TASK).build(), repeatable),
            List.of(route(PRIMARY_ROUTE, PRIMARY_TASK)));
        AutopilotSession repeatableSession = createSession(catalog);
        repeatableSession.configure(PRIMARY_ROUTE, true);
        repeatableSession.onLoggedIn();
        repeatableSession.onGameTick();
        repeatableSession.focusTask(SUGGESTED_TASK);

        repeatableSession.markTaskCompleted(SUGGESTED_TASK);

        assertFalse(repeatableSession.getCurrentAccountState().isManuallyCompleted(SUGGESTED_TASK));
        assertTrue(storage.read(TaskOverrideStore.KEY).isEmpty());
        assertTrue(snapshot(repeatableSession).isUsingFocusedTask());
        assertEquals(SUGGESTED_TASK, snapshot(repeatableSession).getActiveTask().orElseThrow().getId());
    }

    @Test
    void skipTask_alreadySkippedFocusedSuggestion_returnsToRouteImmediately() {
        loginAndSync();
        session.skipTask(SUGGESTED_TASK);
        session.focusTask(SUGGESTED_TASK);
        assertTrue(snapshot(session).isUsingFocusedTask());

        session.skipTask(SUGGESTED_TASK);

        assertEquals(PRIMARY_TASK, activeTaskId());
        assertFalse(snapshot(session).isUsingFocusedTask());
    }

    @Test
    void configure_unknownRoute_usesFirstCatalogRoute() {
        loginAndSync();
        session.configure(SECONDARY_ROUTE, true);

        session.configure("unknown", true);

        assertEquals(PRIMARY_ROUTE, snapshot(session).getRoute().getId());
    }

    @Test
    void configure_legacyRoute_selectsBruhsailerEvenWhenAnotherRouteIsFirst() {
        GuideCatalog catalog = GuideCatalog.of(
            List.of(task(PRIMARY_TASK).build(), task(SECONDARY_TASK).build()),
            List.of(route(PRIMARY_ROUTE, PRIMARY_TASK), route("bruhsailer", SECONDARY_TASK)));
        AutopilotSession legacySession = createSession(catalog);
        legacySession.onLoggedIn();

        legacySession.configure("bruhsailer-ch1", true);
        legacySession.onGameTick();

        assertEquals(Optional.of("bruhsailer"), legacySession.getViewSnapshot().getActiveRouteId());
        assertEquals(SECONDARY_TASK, snapshot(legacySession).getActiveTask().orElseThrow().getId());
    }

    @Test
    void configure_legacyAliasForActiveRoute_preservesAdvancedStepCursor() {
        TaskDefinition task = task(PRIMARY_TASK).steps(List.of(GO_TO, NOTE)).build();
        GuideCatalog catalog = GuideCatalog.of(List.of(task), List.of(route("bruhsailer", PRIMARY_TASK)));
        AutopilotSession legacySession = createSession(catalog);
        legacySession.configure("bruhsailer", true);
        legacySession.onLoggedIn();
        legacySession.onGameTick();
        legacySession.advanceStep(PRIMARY_TASK, 0);

        legacySession.configure("bruhsailer-ch1", true);
        legacySession.onGameTick();

        AutopilotSnapshot snapshot = snapshot(legacySession);
        assertEquals("bruhsailer", snapshot.getRoute().getId());
        assertEquals(Optional.of(NOTE), snapshot.getActiveStep());
        assertEquals(Optional.of(new TaskStepCursor(PRIMARY_TASK, 1)), snapshot.getNextStepCursor());
    }

    @Test
    void onGameTick_noCatalogRoutes_keepsSnapshotEmpty() {
        AutopilotSession emptySession = createSession(GuideCatalog.of(List.of(), List.of()));
        List<SessionViewSnapshot> views = new ArrayList<>();
        emptySession.addListener(views::add);
        emptySession.configure("unknown", true);
        emptySession.onLoggedIn();
        client.location = Optional.of(DESTINATION);

        emptySession.onGameTick();

        assertTrue(emptySession.getLatestSnapshot().isEmpty());
        assertTrue(navigation.targets.isEmpty());
        assertEquals(2, views.size());
        assertEquals(SessionPhase.SYNCING, views.get(0).getPhase());
        assertFalse(views.get(0).isAccountSynced());
        assertTrue(views.get(0).getAutopilotSnapshot().isEmpty());
        assertEquals(SessionPhase.SYNCED, views.get(1).getPhase());
        assertTrue(views.get(1).isAccountSynced());
        assertTrue(views.get(1).getAutopilotSnapshot().isEmpty());
        assertEquals(Optional.of(DESTINATION), views.get(1).getAccountState().getPlayerLocation());
    }

    @Test
    void configure_routeChangesWithSameTask_resetsStepCursor() {
        loginAndSync();
        session.advanceStep(PRIMARY_TASK, 0);

        session.configure(SECONDARY_ROUTE, true);

        assertEquals(SECONDARY_ROUTE, snapshot(session).getRoute().getId());
        assertEquals(Optional.of(GO_TO), snapshot(session).getActiveStep());
    }

    @Test
    void configure_disablesShortestPath_clearsImmediately() {
        loginAndSync();

        session.configure(PRIMARY_ROUTE, false);

        assertEquals(List.of(DESTINATION), navigation.targets);
        assertEquals(1, navigation.clearCalls);
        assertEquals(Optional.of(DESTINATION), snapshot(session).getNavigationTarget());
    }

    @Test
    void configure_unchangedRouteAndInterop_reusesSnapshot() {
        loginAndSync();
        AutopilotSnapshot before = snapshot(session);

        session.configure(PRIMARY_ROUTE, true);

        assertSame(before, snapshot(session));
        assertEquals(List.of(DESTINATION), navigation.targets);
    }

    @Test
    void onTargetConsumerAvailable_loggedIn_replaysSnapshotWithoutReevaluating() {
        loginAndSync();
        session.onTargetConsumerUnavailable();
        AutopilotSnapshot before = snapshot(session);

        session.onTargetConsumerAvailable();

        assertSame(before, snapshot(session));
        assertEquals(List.of(DESTINATION, DESTINATION), navigation.targets);
        assertEquals(0, navigation.clearCalls);
    }

    @Test
    void onTargetConsumerAvailable_interopDisabled_doesNotReplay() {
        loginAndSync();
        session.configure(PRIMARY_ROUTE, false);

        session.onTargetConsumerAvailable();

        assertEquals(List.of(DESTINATION), navigation.targets);
        assertEquals(1, navigation.clearCalls);
    }

    @Test
    void onGameTick_afterConsumerBecomesAvailableDuringLoading_replaysTargetWhenLoggedIn() {
        loginAndSync();
        session.onTargetConsumerUnavailable();
        client.loggedIn = false;
        session.onTargetConsumerAvailable();
        session.onGameTick();
        assertEquals(List.of(DESTINATION), navigation.targets);
        client.loggedIn = true;

        session.onGameTick();

        assertEquals(List.of(DESTINATION, DESTINATION), navigation.targets);
    }

    @Test
    void onGameTick_consumerStopsDuringLoading_doesNotReplayTargetWhenLoggedIn() {
        loginAndSync();
        client.loggedIn = false;
        session.onTargetConsumerAvailable();
        session.onTargetConsumerUnavailable();
        client.loggedIn = true;

        session.onGameTick();

        assertEquals(List.of(DESTINATION), navigation.targets);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void advanceStep_activeTask_clampsAtEnd(int advances) {
        loginAndSync();

        for (int index = 0; index < advances; index++) {
            session.advanceStep(PRIMARY_TASK, snapshot(session).getActiveStepIndex());
        }

        assertEquals(
                advances == 1 ? Optional.of(NOTE) : Optional.empty(),
                snapshot(session).getActiveStep());
        assertEquals(
                Math.min(advances, 2),
                snapshot(session).getNextStepCursor().orElseThrow().getStepIndex());
    }

    @Test
    void rewindStepCursor_afterManualAdvance_rescansFromFirstStep() {
        loginAndSync();
        session.advanceStep(PRIMARY_TASK, 0);

        session.rewindStepCursor(PRIMARY_TASK);

        assertEquals(Optional.of(GO_TO), snapshot(session).getActiveStep());
        assertEquals(List.of(DESTINATION, DESTINATION), navigation.targets);
        assertEquals(1, navigation.clearCalls);
    }

    @Test
    void advanceStep_tickAlreadyAdvancedDisplayedStep_leavesCurrentSnapshotUntouched() {
        loginAndSync();
        int displayedStep = snapshot(session).getActiveStepIndex();
        client.location = Optional.of(DESTINATION);
        session.onGameTick();
        SessionViewSnapshot advanced = session.getViewSnapshot();

        session.advanceStep(PRIMARY_TASK, displayedStep);

        assertSame(advanced, session.getViewSnapshot());
        assertEquals(Optional.of(NOTE), snapshot(session).getActiveStep());
    }

    @Test
    void advanceStep_activeTaskChangedAtSameIndex_leavesNewTasksStepUntouched() {
        loginAndSync();
        int displayedStep = snapshot(session).getActiveStepIndex();
        session.focusTask(SUGGESTED_TASK);
        SessionViewSnapshot focused = session.getViewSnapshot();
        assertEquals(displayedStep, snapshot(session).getActiveStepIndex());

        session.advanceStep(PRIMARY_TASK, displayedStep);

        assertSame(focused, session.getViewSnapshot());
        assertEquals(Optional.of(NOTE), snapshot(session).getActiveStep());
    }

    @Test
    void rewindStepCursor_activeTaskChanged_leavesNewTasksCursorUntouched() {
        loginAndSync();
        session.focusTask(SUGGESTED_TASK);
        session.advanceStep(SUGGESTED_TASK, 0);
        SessionViewSnapshot focused = session.getViewSnapshot();

        session.rewindStepCursor(PRIMARY_TASK);

        assertSame(focused, session.getViewSnapshot());
        assertEquals(SUGGESTED_TASK, activeTaskId());
        assertTrue(snapshot(session).getActiveStep().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("taskOverrides")
    void taskOverride_primaryTask_updatesSnapshotImmediately(
            Consumer<AutopilotSession> before,
            Consumer<AutopilotSession> change,
            String expectedTaskId) {
        loginAndSync();
        before.accept(session);
        List<SessionViewSnapshot> views = new ArrayList<>();
        session.addListener(views::add);

        change.accept(session);

        assertEquals(expectedTaskId, activeTaskId());
        assertEquals(List.of(session.getViewSnapshot()), views);
        assertSame(session.getCurrentAccountState(), views.get(0).getAccountState());
    }

    @ParameterizedTest
    @MethodSource("sessionStops")
    void stopSession_activePath_clearsSnapshotAccountAndPath(Consumer<AutopilotSession> stop) {
        client.location = Optional.of(new WorldLocation(3210, 3210, 0));
        loginAndSync();

        stop.accept(session);

        assertTrue(session.getLatestSnapshot().isEmpty());
        assertTrue(session.getCurrentAccountState().getPlayerLocation().isEmpty());
        assertEquals(List.of(DESTINATION), navigation.targets);
        assertEquals(1, navigation.clearCalls);
    }

    private void loginAndSync() {
        session.configure(PRIMARY_ROUTE, true);
        session.onLoggedIn();
        session.onGameTick();
    }

    private String activeTaskId() {
        return snapshot(session).getActiveTask().orElseThrow().getId();
    }

    private AutopilotSession createSession(GuideCatalog catalog) {
        AccountStateTracker tracker =
                new AccountStateTracker(
                        catalog,
                        client,
                        new AccountStateTracker.ProfileDependencies(
                                new BankCacheStore(storage, gson), overrides, CLOCK));
        return new AutopilotSession(
                catalog,
                new AutopilotEngine(catalog, new RequirementEvaluator(catalog)),
                new AutopilotSession.RuntimeCollaborators(
                        tracker, navigation));
    }

    private static AutopilotSnapshot snapshot(AutopilotSession session) {
        return session.getLatestSnapshot().orElseThrow();
    }

    private static GuideCatalog catalog() {
        TaskDefinition primary = task(PRIMARY_TASK).steps(List.of(GO_TO, NOTE)).build();
        TaskDefinition secondary = task(SECONDARY_TASK).steps(List.of(NOTE)).build();
        TaskDefinition suggestion = task(SUGGESTED_TASK).steps(List.of(NOTE)).build();
        return GuideCatalog.of(
                List.of(primary, secondary, suggestion),
                List.of(
                        route(PRIMARY_ROUTE, PRIMARY_TASK, SECONDARY_TASK),
                        route(SECONDARY_ROUTE, PRIMARY_TASK)));
    }

    private static Stream<Arguments> taskOverrides() {
        Consumer<AutopilotSession> noSetup = session -> {};
        Consumer<AutopilotSession> skip = session -> session.skipTask(PRIMARY_TASK);
        Consumer<AutopilotSession> complete = session -> session.markTaskCompleted(PRIMARY_TASK);
        return Stream.of(
                overrideChange(noSetup, skip, SECONDARY_TASK),
                overrideChange(noSetup, complete, SECONDARY_TASK),
                overrideChange(skip, session -> session.unskipTask(PRIMARY_TASK), PRIMARY_TASK),
                overrideChange(
                        complete,
                        session -> session.unmarkTaskCompleted(PRIMARY_TASK),
                        PRIMARY_TASK),
                overrideChange(skip, AutopilotSession::resetSkippedTasks, PRIMARY_TASK));
    }

    private static Arguments overrideChange(
            Consumer<AutopilotSession> before,
            Consumer<AutopilotSession> change,
            String expectedTaskId) {
        return Arguments.of(before, change, expectedTaskId);
    }

    private static Stream<Consumer<AutopilotSession>> sessionStops() {
        return Stream.of(AutopilotSession::onLoggedOut, AutopilotSession::shutDown);
    }

    private static final class RecordingNavigationTargets implements NavigationTargetSink {
        private final List<WorldLocation> targets = new ArrayList<>();
        private int clearCalls;
        private RuntimeException publishFailure;

        @Override
        public void publishTarget(WorldLocation target) {
            if (publishFailure != null) {
                throw publishFailure;
            }
            targets.add(target);
        }

        @Override
        public void clear() {
            clearCalls++;
        }

        @Override
        public void onTargetConsumerUnavailable() {
        }

        @Override
        public void onTargetConsumerAvailable() {
        }
    }

    private static final class FakeClientStateReader implements ClientStateReader {
        private Optional<WorldLocation> location = Optional.empty();
        private boolean loggedIn = true;

        @Override
        public boolean isLoggedIn() {
            return loggedIn;
        }

        @Override
        public boolean isBankOpen() {
            return false;
        }

        @Override
        public int getRealSkillLevel(Skill skill) {
            return 1;
        }

        @Override
        public int getSkillExperience(Skill skill) {
            return 0;
        }

        @Override
        public QuestState getQuestState(Quest quest) {
            return QuestState.NOT_STARTED;
        }

        @Override
        public int getVarbitValue(int varbitId) {
            return 0;
        }

        @Override
        public int getVarpValue(int varpId) {
            return 0;
        }

        @Override
        public Optional<Map<Integer, Integer>> readItemContainer(int inventoryId) {
            return Optional.empty();
        }

        @Override
        public Optional<WorldLocation> getPlayerLocation() {
            return location;
        }
    }
}
