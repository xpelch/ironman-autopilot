package com.ironmanautopilot.overlay;

import com.google.inject.Inject;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.NavigationTargetSink;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;

public final class ShortestPathBridge implements NavigationTargetSink {
    private static final String NAMESPACE = "shortestpath";
    private static final String ACTION_PATH = "path";
    private static final String ACTION_CLEAR = "clear";
    private static final String ACTION_GET_TARGET = "getTarget";
    private static final String RESPONSE_CURRENT_TARGET = "currentTarget";
    private static final String KEY_REQUEST_ID = "id";
    private static final String KEY_TARGET_SET = "set";
    private static final String KEY_TARGET = "target";

    private final EventBus eventBus;
    private final ClientThread clientThread;
    private Optional<WorldLocation> lastSentTarget = Optional.empty();
    private boolean consumerAvailable = true;
    private PendingClear pendingClear;

    @Inject
    public ShortestPathBridge(EventBus eventBus, ClientThread clientThread) {
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus");
        this.clientThread = Objects.requireNonNull(clientThread, "clientThread");
    }

    @Override
    public void publishTarget(WorldLocation target) {
        Objects.requireNonNull(target, "target");

        if (!consumerAvailable || target.equals(lastSentTarget.orElse(null))) {
            return;
        }

        invalidateTarget();
        lastSentTarget = Optional.of(target);
        eventBus.post(new PluginMessage(NAMESPACE, ACTION_PATH, Map.of(KEY_TARGET, toWorldPoint(target))));
    }

    @Override
    public void clear() {
        if (lastSentTarget.isEmpty()) {
            return;
        }

        WorldLocation expectedTarget = lastSentTarget.orElseThrow();
        invalidateTarget();

        // PluginManager unregisters the plugin before shutdown, so the query owns its subscription.
        PendingClear request = new PendingClear();
        pendingClear = request;
        request.subscription = eventBus.register(
            PluginMessage.class,
            response -> clientThread.invoke(() -> onClearResponse(request, expectedTarget, response)),
            0);
        // Shortest Path also enqueues path changes. Query after earlier changes have run.
        clientThread.invokeLater(() -> queryTargetForClear(request));
    }

    private void queryTargetForClear(PendingClear request) {
        if (pendingClear != request) {
            return;
        }

        eventBus.post(new PluginMessage(NAMESPACE, ACTION_GET_TARGET, Map.of(KEY_REQUEST_ID, request)));

        // Shortest Path enqueues its response on the client thread before returning from getTarget.
        clientThread.invokeLater(() -> finishClear(request));
    }

    @Override
    public void onTargetConsumerUnavailable() {
        consumerAvailable = false;
        invalidateTarget();
    }

    @Override
    public void onTargetConsumerAvailable() {
        consumerAvailable = true;
        invalidateTarget();
    }

    private void onClearResponse(PendingClear request, WorldLocation expectedTarget, PluginMessage response) {
        if (pendingClear != request || !NAMESPACE.equals(response.getNamespace())) {
            return;
        }
        if (ACTION_PATH.equals(response.getName()) || ACTION_CLEAR.equals(response.getName())) {
            finishClear(request);
            return;
        }

        Map<String, Object> data = response.getData();
        if (!RESPONSE_CURRENT_TARGET.equals(response.getName())
                || data == null || data.get(KEY_REQUEST_ID) != request) {
            return;
        }

        finishClear(request);
        // Shortest Path reports the search start for both player-relative and custom routes.
        if (Boolean.TRUE.equals(data.get(KEY_TARGET_SET))
                && List.of(toWorldPoint(expectedTarget)).equals(data.get(KEY_TARGET))) {
            eventBus.post(new PluginMessage(NAMESPACE, ACTION_CLEAR));
        }
    }

    private static WorldPoint toWorldPoint(WorldLocation target) {
        return new WorldPoint(target.getWorldX(), target.getWorldY(), target.getPlane());
    }

    private void invalidateTarget() {
        lastSentTarget = Optional.empty();
        if (pendingClear != null) {
            finishClear(pendingClear);
        }
    }

    private void finishClear(PendingClear request) {
        if (pendingClear == request) {
            eventBus.unregister(request.subscription);
            pendingClear = null;
        }
    }

    private static final class PendingClear {
        private EventBus.Subscriber subscription;
    }
}
