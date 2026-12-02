package com.ironmanautopilot.state;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.overlay.ShortestPathBridge;

import lombok.extern.slf4j.Slf4j;

import java.util.Objects;
import java.util.Optional;

/** Mutations run on the client thread once the session is published. */
@Slf4j
public final class AutopilotSession {
    private final GuideCatalog catalog;
    private final AutopilotEngine engine;
    private final AccountStateTracker tracker;
    private final ShortestPathBridge shortestPathBridge;

    private Optional<String> activeRouteId = Optional.empty();
    private Optional<RouteDefinition> activeRoute;
    private boolean shortestPathEnabled;
    private Optional<String> focusedTaskId = Optional.empty();
    private Optional<TaskStepCursor> stepCursor = Optional.empty();
    private boolean loggedIn;
    private boolean accountSynced;
    private volatile Optional<AutopilotSnapshot> latestSnapshot = Optional.empty();

    public AutopilotSession(
            GuideCatalog catalog, AutopilotEngine engine, RuntimeCollaborators collaborators) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.engine = Objects.requireNonNull(engine, "engine");
        tracker = collaborators.tracker;
        shortestPathBridge = collaborators.shortestPathBridge;
        activeRoute = catalog.getAllRoutes().stream().findFirst();
    }

    public void configure(String routeId, boolean shortestPathEnabled) {
        Objects.requireNonNull(routeId, "routeId");

        if (activeRouteId.filter(routeId::equals).isEmpty()) {
            activeRouteId = Optional.of(routeId);
            activeRoute = catalog.findRoute(routeId).or(() -> fallbackRoute(routeId));
            stepCursor = Optional.empty();
        }

        this.shortestPathEnabled = shortestPathEnabled;

        if (!shortestPathEnabled) {
            shortestPathBridge.clear();
        }

        evaluateCurrentState();
    }

    public void onLoggedIn() {
        if (loggedIn) {
            return;
        }

        tracker.onLoggedIn();
        loggedIn = true;
    }

    public void onLoggedOut() {
        loggedIn = false;
        accountSynced = false;
        stepCursor = Optional.empty();
        focusedTaskId = Optional.empty();
        latestSnapshot = Optional.empty();
        tracker.onLoggedOut();
        shortestPathBridge.clear();
    }

    public void onGameTick() {
        if (!loggedIn) {
            return;
        }

        if (refreshAccountState() || latestSnapshot.isEmpty()) {
            evaluateCurrentState();
        }
    }

    public void focusTask(String taskId) {
        Objects.requireNonNull(taskId, "taskId");

        if (loggedIn && focusedTaskId.filter(taskId::equals).isEmpty()) {
            focusedTaskId = Optional.of(taskId);
            evaluateCurrentState();
        }
    }

    public void clearFocusedTask() {
        focusedTaskId = Optional.empty();
        evaluateCurrentState();
    }

    public void advanceStep() {
        AutopilotSnapshot snapshot = latestSnapshot.orElse(null);

        if (snapshot == null || snapshot.getActiveStep().isEmpty()) {
            return;
        }

        TaskDefinition task = snapshot.getActiveTask().orElseThrow();
        int nextIndex = Math.min(snapshot.getActiveStepIndex() + 1, task.getSteps().size());
        stepCursor = Optional.of(new TaskStepCursor(task.getId(), nextIndex));
        evaluateCurrentState();
    }

    public void rewindStepCursor() {
        stepCursor = Optional.empty();
        evaluateCurrentState();
    }

    public void markTaskCompleted(String taskId) {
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
        return latestSnapshot;
    }

    public AccountState getCurrentAccountState() {
        return tracker.getCurrentState();
    }

    public void shutDown() {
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
        accountSynced |= updated;
        return updated;
    }

    private void refreshAfterOverride() {
        if (loggedIn) {
            refreshAccountState();
            evaluateCurrentState();
        }
    }

    private void evaluateCurrentState() {
        if (!loggedIn || !accountSynced || activeRoute.isEmpty()) {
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

        latestSnapshot = Optional.of(snapshot);
        shortestPathBridge.syncTarget(snapshot.getNavigationTarget(), shortestPathEnabled);
    }

    public static final class RuntimeCollaborators {
        private final AccountStateTracker tracker;
        private final ShortestPathBridge shortestPathBridge;

        public RuntimeCollaborators(
                AccountStateTracker tracker, ShortestPathBridge shortestPathBridge) {
            this.tracker = Objects.requireNonNull(tracker, "tracker");
            this.shortestPathBridge =
                    Objects.requireNonNull(shortestPathBridge, "shortestPathBridge");
        }
    }
}
