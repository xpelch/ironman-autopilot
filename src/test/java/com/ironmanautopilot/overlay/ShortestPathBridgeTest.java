package com.ironmanautopilot.overlay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.WorldLocation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public final class ShortestPathBridgeTest {
    private static final WorldLocation TARGET = new WorldLocation(3200, 3210, 2);
    private static final WorldLocation REPLACEMENT = new WorldLocation(3201, 3210, 2);
    private static final WorldPoint PLAYER_START = new WorldPoint(3200, 3200, 2);

    private final EventBus eventBus = new EventBus();
    private final Queue<Runnable> clientCallbacks = new ArrayDeque<>();
    private final List<PluginMessage> messages = new ArrayList<>();
    private final ShortestPathBridge bridge = new ShortestPathBridge(eventBus, new ClientThread() {
        @Override
        public void invoke(Runnable callback) {
            if (onClientThread) {
                callback.run();
            } else {
                invokeLater(callback);
            }
        }

        @Override
        public void invokeLater(Runnable callback) {
            clientCallbacks.add(callback);
        }
    });
    private Object currentTarget;
    private boolean respondToGetTarget = true;
    private boolean onClientThread = true;

    @BeforeEach
    void connectShortestPath() {
        eventBus.register(PluginMessage.class, this::receiveMessage, 1);
    }

    @Test
    void publishTarget_location_publishesPathWithWorldPoint() {
        bridge.publishTarget(TARGET);

        assertEquals(1, messages.size());
        PluginMessage message = messages.get(0);
        assertEquals("shortestpath", message.getNamespace());
        assertEquals("path", message.getName());
        assertEquals(Map.of("target", new WorldPoint(3200, 3210, 2)), message.getData());
    }

    @Test
    void publishTarget_sameCoordinates_deduplicatesPathMessages() {
        bridge.publishTarget(TARGET);

        bridge.publishTarget(new WorldLocation(3200, 3210, 2));

        assertEquals(1, messages.size());
    }

    @Test
    void publishTarget_changedCoordinates_replacesPath() {
        bridge.publishTarget(TARGET);

        bridge.publishTarget(new WorldLocation(3200, 3210, 1));

        assertEquals(2, messages.size());
        PluginMessage message = messages.get(1);
        assertEquals("path", message.getName());
        assertEquals(Map.of("target", new WorldPoint(3200, 3210, 1)), message.getData());
    }

    @Test
    void clear_repeatedWithMatchingTarget_clearsActivePathOnlyOnce() {
        bridge.publishTarget(TARGET);
        bridge.clear();

        bridge.clear();
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "currentTarget", "clear"), messageNames());
        assertEquals("shortestpath", messages.get(3).getNamespace());
    }

    @Test
    void clear_withoutActivePath_publishesNothing() {
        bridge.clear();

        assertTrue(messages.isEmpty());
    }

    @Test
    void clear_previousPath_allowsSendingSameTargetAgain() {
        bridge.publishTarget(TARGET);
        bridge.clear();
        runClientCallbacks();
        messages.clear();

        bridge.publishTarget(TARGET);

        assertEquals(List.of("path"), messageNames());
    }

    @Test
    void clear_manualDestination_keepsManualPath() {
        bridge.publishTarget(TARGET);
        WorldPoint manualTarget = new WorldPoint(3100, 3050, 0);
        clientCallbacks.add(() -> currentTarget = manualTarget);

        bridge.clear();
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
        assertEquals(manualTarget, currentTarget);
    }

    @Test
    void clear_targetQueryUnsupported_keepsPathAndIgnoresLateResponse() {
        bridge.publishTarget(TARGET);
        respondToGetTarget = false;

        bridge.clear();
        runClientCallbacks();

        PluginMessage request = messages.get(1);
        eventBus.post(currentTargetResponse(request.getData().get("id"), currentTarget));
        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
    }

    @Test
    void clear_targetReplacedBeforeQuery_skipsTargetQuery() {
        bridge.publishTarget(TARGET);
        bridge.clear();
        bridge.publishTarget(REPLACEMENT);

        runClientCallbacks();

        assertEquals(List.of("path", "path"), messageNames());
    }

    @Test
    void clear_consumerStopsBeforeQuery_skipsTargetQuery() {
        bridge.publishTarget(TARGET);
        bridge.clear();
        bridge.onTargetConsumerUnavailable();

        runClientCallbacks();

        assertEquals(List.of("path"), messageNames());
    }

    @Test
    void clear_replacementPathBeforeResponse_keepsNewPath() {
        bridge.publishTarget(TARGET);
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();

        bridge.publishTarget(REPLACEMENT);
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "path", "currentTarget"), messageNames());
        assertEquals(new WorldPoint(3201, 3210, 2), currentTarget);
    }

    @Test
    void clear_unrelatedId_ignoresResponse() {
        bridge.publishTarget(TARGET);
        respondToGetTarget = false;
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();

        eventBus.post(currentTargetResponse(new Object(), currentTarget));

        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
    }

    @Test
    void clear_matchingResponseFromForeignNamespace_ignoresResponse() {
        bridge.publishTarget(TARGET);
        respondToGetTarget = false;
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();
        PluginMessage matchingResponse = currentTargetResponse(messages.get(1).getData().get("id"), currentTarget);

        eventBus.post(new PluginMessage("another-plugin", matchingResponse.getName(), matchingResponse.getData()));

        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
    }

    @Test
    void clear_pathFromAnotherProducerBeforeResponse_leavesNewPathInPlace() {
        bridge.publishTarget(TARGET);
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();
        WorldPoint newTarget = new WorldPoint(3201, 3210, 2);

        eventBus.post(new PluginMessage("shortestpath", "path", Map.of("target", newTarget)));
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "path", "currentTarget"), messageNames());
        assertEquals(newTarget, currentTarget);
    }

    @Test
    void clear_externalClearBeforeResponse_doesNotSendSecondClear() {
        bridge.publishTarget(TARGET);
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();

        eventBus.post(new PluginMessage("shortestpath", "clear"));
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "clear", "currentTarget"), messageNames());
    }

    @Test
    void clear_matchingResponsePostedOffThread_defersHandlingToClientThread() {
        bridge.publishTarget(TARGET);
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();
        onClientThread = false;

        clientCallbacks.remove().run();

        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
        assertEquals(2, clientCallbacks.size());
    }

    @Test
    void onTargetConsumerAvailable_afterStop_replaysTargetWithoutClearing() {
        bridge.publishTarget(TARGET);
        bridge.onTargetConsumerUnavailable();
        bridge.publishTarget(TARGET);
        bridge.onTargetConsumerAvailable();

        bridge.publishTarget(TARGET);

        assertEquals(List.of("path", "path"), messageNames());
    }

    @Test
    void syncRouteQuery_smallMovementAndThenEightTiles_throttlesQueries() {
        bridge.syncRouteQuery(new WorldLocation(3200, 3200, 2), TARGET, true);
        bridge.syncRouteQuery(new WorldLocation(3207, 3200, 2), TARGET, true);

        bridge.syncRouteQuery(new WorldLocation(3208, 3200, 2), TARGET, true);

        assertEquals(List.of("query", "query"), messageNames());
        assertEquals(PLAYER_START, messages.get(0).getData().get("start"));
        assertEquals(new WorldPoint(3200, 3210, 2), messages.get(0).getData().get("target"));
    }

    @Test
    void onPluginMessage_matchingResult_filtersAndLimitsInstructions() {
        bridge.syncRouteQuery(new WorldLocation(3200, 3200, 2), TARGET, true);
        Object queryId = messages.get(0).getData().get("id");

        bridge.onPluginMessage(new PluginMessage("shortestpath", "result", Map.of(
            "id", queryId, "transports", List.of("invalid", Map.of("displayInfo", 42),
                Map.of("displayInfo", "  Boat "), Map.of("displayInfo", "Boat"),
                Map.of("displayInfo", " "), Map.of("displayInfo", "Gate"), Map.of("displayInfo", "Portal")))));

        assertEquals(List.of("Boat", "Gate"), bridge.getTransportInstructions());
    }

    @Test
    void onPluginMessage_clearedQuery_ignoresLateResult() {
        bridge.syncRouteQuery(new WorldLocation(3200, 3200, 2), TARGET, true);
        Object queryId = messages.get(0).getData().get("id");
        bridge.clearRouteInstructions();

        bridge.onPluginMessage(new PluginMessage("shortestpath", "result", Map.of(
            "id", queryId, "transports", List.of(Map.of("displayInfo", "Boat")))));

        assertTrue(bridge.getTransportInstructions().isEmpty());
    }

    private List<String> messageNames() {
        return messages.stream().map(PluginMessage::getName).collect(Collectors.toList());
    }

    private void runClientCallbacks() {
        while (!clientCallbacks.isEmpty()) {
            clientCallbacks.remove().run();
        }
    }

    private void receiveMessage(PluginMessage message) {
        messages.add(message);
        switch (message.getName()) {
            case "path":
                clientCallbacks.add(() -> currentTarget = message.getData().get("target"));
                break;
            case "getTarget":
                if (respondToGetTarget) {
                    PluginMessage response = currentTargetResponse(message.getData().get("id"), currentTarget);
                    clientCallbacks.add(() -> eventBus.post(response));
                }
                break;
            case "clear":
                currentTarget = null;
                break;
            default:
                break;
        }
    }

    private static PluginMessage currentTargetResponse(Object requestId, Object target) {
        Map<String, Object> data = target == null
            ? Map.of("id", requestId, "set", false)
            : Map.of("id", requestId, "set", true, "start", PLAYER_START, "target", List.of(target));
        return new PluginMessage("shortestpath", "currentTarget", data);
    }
}
