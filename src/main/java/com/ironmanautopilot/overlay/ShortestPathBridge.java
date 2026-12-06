package com.ironmanautopilot.overlay;

import com.google.inject.Inject;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.NavigationTargetSink;
import java.util.ArrayList;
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

    private static final int QUERY_DISTANCE = 8;
    private static final int MAX_TRANSPORT_INSTRUCTIONS = 2;

    private WorldLocation lastQueriedStart;
    private WorldLocation lastQueriedTarget;
    private Object activeQueryId;
    private volatile List<String> transportInstructions = List.of();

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
        clearRouteInstructions();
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
        clearRouteInstructions();
        consumerAvailable = false;
        invalidateTarget();
    }

    @Override
    public void onTargetConsumerAvailable() {
        clearRouteInstructions();
        consumerAvailable = true;
        invalidateTarget();
    }

    public synchronized void syncRouteQuery(WorldLocation startLocation, WorldLocation targetLocation, boolean enabled) {
        if (!enabled || !consumerAvailable || startLocation == null || targetLocation == null) {
            clearRouteInstructions();
            return;
        }

        if (targetLocation.equals(lastQueriedTarget) && lastQueriedStart != null
                && startLocation.getPlane() == lastQueriedStart.getPlane()
                && startLocation.distanceTo(lastQueriedStart) < QUERY_DISTANCE) {
            return;
        }

        if (!targetLocation.equals(lastQueriedTarget)) {
            transportInstructions = List.of();
        }
        lastQueriedStart = startLocation;
        lastQueriedTarget = targetLocation;
        activeQueryId = new Object();
        eventBus.post(new PluginMessage(NAMESPACE, "query", Map.of(
            KEY_REQUEST_ID, activeQueryId, "start", toWorldPoint(startLocation),
            KEY_TARGET, toWorldPoint(targetLocation))));
    }

    public synchronized void onPluginMessage(PluginMessage message) {
        Map<String, Object> data = message.getData();
        if (!NAMESPACE.equals(message.getNamespace()) || !"result".equals(message.getName())
                || data == null || activeQueryId == null || !Objects.equals(data.get(KEY_REQUEST_ID), activeQueryId)) {
            return;
        }

        transportInstructions = parseTransportInstructions(data.get("transports"));
    }

    private static List<String> parseTransportInstructions(Object transports) {
        if (!(transports instanceof List<?>)) {
            return List.of();
        }

        List<String> instructions = new ArrayList<>();
        for (Object transport : (List<?>) transports) {
            if (!(transport instanceof Map<?, ?>)) {
                continue;
            }
            Object displayInfo = ((Map<?, ?>) transport).get("displayInfo");
            if (!(displayInfo instanceof String) || ((String) displayInfo).isBlank()) {
                continue;
            }
            String instruction = ((String) displayInfo).trim();
            if (instructions.isEmpty() || !instruction.equals(instructions.get(instructions.size() - 1))) {
                instructions.add(instruction);
            }
            if (instructions.size() == MAX_TRANSPORT_INSTRUCTIONS) {
                break;
            }
        }
        return List.copyOf(instructions);
    }

    public List<String> getTransportInstructions() {
        return transportInstructions;
    }

    public synchronized void clearRouteInstructions() {
        lastQueriedStart = null;
        lastQueriedTarget = null;
        activeQueryId = null;
        transportInstructions = List.of();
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
