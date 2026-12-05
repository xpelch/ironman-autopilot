package com.ironmanautopilot.state;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;

import lombok.extern.slf4j.Slf4j;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Mutations run on the client thread once the session is published. */
@Slf4j
public final class AutopilotSession {
    private static final String LEGACY_BRUHSAILER_ROUTE_ID = "bruhsailer-ch1";
    private static final String BRUHSAILER_ROUTE_ID = "bruhsailer";

    private final GuideCatalog catalog;
    private final AutopilotEngine engine;
    private final AccountStateTracker tracker;
    private final NavigationTargetSink navigationTargets;
    private final CopyOnWriteArrayList<Consumer<SessionViewSnapshot>> listeners = new CopyOnWriteArrayList<>();

    private Optional<String> activeRouteId = Optional.empty();
    private Optional<RouteDefinition> activeRoute;
    private boolean shortestPathEnabled;
    private boolean guidancePaused;
    private boolean navigationReplayPending;
    private Optional<String> focusedTaskId = Optional.empty();
    private Optional<TaskStepCursor> stepCursor = Optional.empty();
    private SessionPhase phase = SessionPhase.OFFLINE;
    private volatile SessionViewSnapshot viewSnapshot;

    public AutopilotSession(
            GuideCatalog catalog, AutopilotEngine engine, RuntimeCollaborators collaborators) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.engine = Objects.requireNonNull(engine, "engine");
        tracker = collaborators.tracker;
        navigationTargets = collaborators.navigationTargets;
        activeRoute = catalog.getAllRoutes().stream().findFirst();
        viewSnapshot = new SessionViewSnapshot(phase, Optional.empty(), tracker.getCurrentState());
    }

    public void configure(String routeId, boolean shortestPathEnabled) {
        Objects.requireNonNull(routeId, "routeId");

        String configuredRouteId = LEGACY_BRUHSAILER_ROUTE_ID.equals(routeId) ? BRUHSAILER_ROUTE_ID : routeId;
        boolean routeChanged = activeRouteId.filter(configuredRouteId::equals).isEmpty();
        if (!routeChanged && this.shortestPathEnabled == shortestPathEnabled) {
            return;
        }

        if (routeChanged) {
            activeRouteId = Optional.of(configuredRouteId);
            activeRoute = catalog.findRoute(configuredRouteId).or(() -> fallbackRoute(configuredRouteId));
            stepCursor = Optional.empty();
        }

        this.shortestPathEnabled = shortestPathEnabled;
        evaluateCurrentState();
    }

    public void onLoggedIn() {
        if (phase != SessionPhase.OFFLINE) {
            return;
        }

        tracker.onLoggedIn();
        phase = SessionPhase.SYNCING;
        publishViewSnapshot(Optional.empty());
    }

    public void onLoggedOut() {
        boolean wasLoggedIn = phase != SessionPhase.OFFLINE;
        phase = SessionPhase.OFFLINE;
        navigationReplayPending = false;
        stepCursor = Optional.empty();
        focusedTaskId = Optional.empty();
        tracker.onLoggedOut();

        if (wasLoggedIn || viewSnapshot.isGuidancePaused() != guidancePaused) {
            publishViewSnapshot(Optional.empty());
        } else {
            navigationTargets.clear();
        }
    }

    public void onGameTick() {
        if (phase == SessionPhase.OFFLINE) {
            return;
        }

        if (refreshAccountState() || getLatestSnapshot().isEmpty()) {
            evaluateCurrentState();
        } else if (navigationReplayPending) {
            replayNavigationTarget();
        }
    }

    public void onTargetConsumerUnavailable() {
        navigationReplayPending = false;
        navigationTargets.onTargetConsumerUnavailable();
    }

    public void onTargetConsumerAvailable() {
        navigationTargets.onTargetConsumerAvailable();
        navigationReplayPending = phase != SessionPhase.OFFLINE && shortestPathEnabled && !guidancePaused;
        if (navigationReplayPending) {
            replayNavigationTarget();
        }
    }

    public void focusTask(String taskId) {
        Objects.requireNonNull(taskId, "taskId");

        if (phase != SessionPhase.OFFLINE && focusedTaskId.filter(taskId::equals).isEmpty()) {
            focusedTaskId = Optional.of(taskId);
            evaluateCurrentState();
        }
    }

    public void clearFocusedTask() {
        focusedTaskId = Optional.empty();
        evaluateCurrentState();
    }

    public void advanceStep(String expectedTaskId, int expectedStepIndex) {
        AutopilotSnapshot snapshot = getSnapshotForTask(expectedTaskId).orElse(null);

        if (snapshot == null || snapshot.getActiveStepIndex() != expectedStepIndex
                || snapshot.getActiveStep().isEmpty()) {
            return;
        }

        TaskDefinition task = snapshot.getActiveTask().orElseThrow();
        int nextIndex = Math.min(snapshot.getActiveStepIndex() + 1, task.getSteps().size());
        stepCursor = Optional.of(new TaskStepCursor(task.getId(), nextIndex));
        evaluateCurrentState();
    }

    public void rewindStepCursor(String expectedTaskId) {
        if (getSnapshotForTask(expectedTaskId).isEmpty()) {
            return;
        }

        stepCursor = Optional.empty();
        evaluateCurrentState();
    }

    private Optional<AutopilotSnapshot> getSnapshotForTask(String expectedTaskId) {
        Objects.requireNonNull(expectedTaskId, "expectedTaskId");
        return getLatestSnapshot().filter(snapshot -> snapshot.getActiveTask()
            .map(TaskDefinition::getId)
            .filter(expectedTaskId::equals)
            .isPresent());
    }

    public void markTaskCompleted(String taskId) {
        if (catalog.findTask(taskId).filter(TaskDefinition::isRepeatable).isPresent()) {
            return;
        }

        tracker.markTaskCompleted(taskId);
        refreshAfterOverride();
    }

    public void unmarkTaskCompleted(String taskId) {
        tracker.unmarkTaskCompleted(taskId);
        refreshAfterOverride();
    }

    public void skipTask(String taskId) {
        tracker.skipTask(taskId);

        if (focusedTaskId.filter(taskId::equals).isPresent()) {
            focusedTaskId = Optional.empty();
        }

        refreshAfterOverride();
    }

    public void unskipTask(String taskId) {
        tracker.unskipTask(taskId);
        refreshAfterOverride();
    }

    public void resetSkippedTasks() {
        tracker.resetSkippedTasks();
        refreshAfterOverride();
    }

    public Optional<AutopilotSnapshot> getLatestSnapshot() {
        return viewSnapshot.getAutopilotSnapshot();
    }

    public AccountState getCurrentAccountState() {
        return viewSnapshot.getAccountState();
    }

    public SessionViewSnapshot getViewSnapshot() {
        return viewSnapshot;
    }

    public boolean isGuidancePaused() {
        return viewSnapshot.isGuidancePaused();
    }

    public void setGuidancePaused(boolean paused) {
        if (guidancePaused == paused) {
            return;
        }

        guidancePaused = paused;
        publishViewSnapshot(getLatestSnapshot());
    }

    public void addListener(Consumer<SessionViewSnapshot> listener) {
        listeners.addIfAbsent(Objects.requireNonNull(listener, "listener"));
    }

    public void removeListener(Consumer<SessionViewSnapshot> listener) {
        listeners.remove(Objects.requireNonNull(listener, "listener"));
    }

    public void shutDown() {
        guidancePaused = false;
        onLoggedOut();
    }

    private Optional<RouteDefinition> fallbackRoute(String routeId) {
        Optional<RouteDefinition> fallback = catalog.getAllRoutes().stream().findFirst();
        log.debug(
                "Unknown Ironman Autopilot route '{}', using {}",
                routeId,
                fallback.map(RouteDefinition::getId));
        return fallback;
    }

    private boolean refreshAccountState() {
        boolean updated = tracker.onGameTick().isPresent();
        if (updated) {
            phase = SessionPhase.SYNCED;
        }
        return updated;
    }

    private void refreshAfterOverride() {
        if (phase != SessionPhase.OFFLINE) {
            refreshAccountState();
            evaluateCurrentState();
        }
    }

    private void evaluateCurrentState() {
        if (phase != SessionPhase.SYNCED) {
            return;
        }

        if (activeRoute.isEmpty()) {
            if (!viewSnapshot.isAccountSynced() || getCurrentAccountState() != tracker.getCurrentState()) {
                publishViewSnapshot(Optional.empty());
            }
            return;
        }

        String routeId = activeRoute.orElseThrow().getId();
        AccountState accountState = tracker.getCurrentState();
        AutopilotRequest.Builder request = AutopilotRequest.builder(routeId, accountState);
        request.stepCursor(stepCursor);
        focusedTaskId.ifPresent(request::focusedTaskId);

        AutopilotSnapshot snapshot = engine.evaluate(request.build());
        stepCursor = snapshot.getNextStepCursor();

        if (!snapshot.isUsingFocusedTask()) {
            focusedTaskId = Optional.empty();
        }

        publishViewSnapshot(Optional.of(snapshot));
    }

    private void publishViewSnapshot(Optional<AutopilotSnapshot> snapshot) {
        SessionViewSnapshot published = new SessionViewSnapshot(
            phase, snapshot, tracker.getCurrentState()).withGuidancePaused(guidancePaused);
        viewSnapshot = published;

        try {
            if (published.isLoggedIn() && !guidancePaused) {
                snapshot.ifPresent(this::syncNavigationTarget);
            } else {
                navigationReplayPending = false;
                navigationTargets.clear();
            }
        } finally {
            notifyListeners(published);
        }
    }

    private void notifyListeners(SessionViewSnapshot published) {
        for (Consumer<SessionViewSnapshot> listener : listeners) {
            try {
                listener.accept(published);
            } catch (RuntimeException exception) {
                log.debug("Ironman Autopilot session listener failed", exception);
            }
        }
    }

    private void replayNavigationTarget() {
        if (tracker.isLoggedIn()) {
            getLatestSnapshot().ifPresent(this::syncNavigationTarget);
        }
    }

    private void syncNavigationTarget(AutopilotSnapshot snapshot) {
        navigationReplayPending = false;
        Optional<WorldLocation> target = snapshot.getNavigationTarget();
        if (!guidancePaused && shortestPathEnabled && target.isPresent()) {
            navigationTargets.publishTarget(target.orElseThrow());
        } else {
            navigationTargets.clear();
        }
    }

    public static final class RuntimeCollaborators {
        private final AccountStateTracker tracker;
        private final NavigationTargetSink navigationTargets;

        public RuntimeCollaborators(
                AccountStateTracker tracker, NavigationTargetSink navigationTargets) {
            this.tracker = Objects.requireNonNull(tracker, "tracker");
            this.navigationTargets = Objects.requireNonNull(navigationTargets, "navigationTargets");
        }
    }
}
