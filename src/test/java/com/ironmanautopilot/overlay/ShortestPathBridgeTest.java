package com.ironmanautopilot.overlay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.WorldLocation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Queue;
import java.util.stream.Collectors;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public final class ShortestPathBridgeTest {
    private static final Optional<WorldLocation> TARGET = Optional.of(new WorldLocation(3200, 3210, 2));

    private final EventBus eventBus = new EventBus();
    private final Queue<Runnable> clientCallbacks = new ArrayDeque<>();
    private final List<PluginMessage> messages = new ArrayList<>();
    private final ShortestPathBridge bridge = new ShortestPathBridge(eventBus, clientCallbacks::add);
    private Object currentTarget;
    private boolean respondToGetTarget = true;

    @BeforeEach
    void connectShortestPath() {
        eventBus.register(PluginMessage.class, this::receiveMessage, 1);
    }

    @Test
    void syncTarget_enabledWithLocation_publishesPathWithWorldPoint() {
        bridge.syncTarget(TARGET, true);

        assertEquals(1, messages.size());
        PluginMessage message = messages.get(0);
        assertEquals("shortestpath", message.getNamespace());
        assertEquals("path", message.getName());
        assertEquals(Map.of("target", new WorldPoint(3200, 3210, 2)), message.getData());
    }

    @Test
    void syncTarget_sameCoordinates_deduplicatesPathMessages() {
        bridge.syncTarget(TARGET, true);

        bridge.syncTarget(Optional.of(new WorldLocation(3200, 3210, 2)), true);

        assertEquals(1, messages.size());
    }

    @Test
    void syncTarget_changedCoordinates_replacesPath() {
        bridge.syncTarget(TARGET, true);

        bridge.syncTarget(Optional.of(new WorldLocation(3200, 3210, 1)), true);

        assertEquals(2, messages.size());
        PluginMessage message = messages.get(1);
        assertEquals("path", message.getName());
        assertEquals(Map.of("target", new WorldPoint(3200, 3210, 1)), message.getData());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void syncTarget_targetMissingOrDisabled_clearsActivePathOnlyOnce(boolean enabled) {
        bridge.syncTarget(TARGET, true);
        Optional<WorldLocation> next = enabled ? Optional.empty() : TARGET;

        bridge.syncTarget(next, enabled);
        bridge.syncTarget(next, enabled);
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "currentTarget", "clear"), messageNames());
        assertEquals("shortestpath", messages.get(3).getNamespace());
    }

    @Test
    void syncTarget_disabledWithoutActivePath_publishesNothing() {
        bridge.syncTarget(TARGET, false);

        assertTrue(messages.isEmpty());
    }

    @Test
    void clear_previousPath_allowsSendingSameTargetAgain() {
        bridge.syncTarget(TARGET, true);
        bridge.clear();
        runClientCallbacks();
        messages.clear();

        bridge.syncTarget(TARGET, true);

        assertEquals(List.of("path"), messageNames());
    }

    @Test
    void clear_manualDestination_keepsManualPath() {
        bridge.syncTarget(TARGET, true);
        WorldPoint manualTarget = new WorldPoint(3100, 3050, 0);
        clientCallbacks.add(() -> currentTarget = manualTarget);

        bridge.clear();
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
        assertEquals(manualTarget, currentTarget);
    }

    @Test
    void clear_targetQueryUnsupported_keepsPathAndIgnoresLateResponse() {
        bridge.syncTarget(TARGET, true);
        respondToGetTarget = false;

        bridge.clear();
        runClientCallbacks();

        PluginMessage request = messages.get(1);
        eventBus.post(currentTargetResponse(request.getData().get("id"), currentTarget));
        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
    }

    @Test
    void clear_replacementPathBeforeResponse_keepsNewPath() {
        bridge.syncTarget(TARGET, true);
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();

        bridge.syncTarget(Optional.of(new WorldLocation(3201, 3210, 2)), true);
        runClientCallbacks();

        assertEquals(List.of("path", "getTarget", "path", "currentTarget"), messageNames());
        assertEquals(new WorldPoint(3201, 3210, 2), currentTarget);
    }

    @Test
    void clear_unrelatedId_ignoresResponse() {
        bridge.syncTarget(TARGET, true);
        respondToGetTarget = false;
        bridge.clear();
        clientCallbacks.remove().run();
        clientCallbacks.remove().run();

        eventBus.post(currentTargetResponse(new Object(), currentTarget));

        assertEquals(List.of("path", "getTarget", "currentTarget"), messageNames());
    }

    @Test
    void clear_pathFromAnotherProducerBeforeResponse_leavesNewPathInPlace() {
        bridge.syncTarget(TARGET, true);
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
    void onTargetConsumerAvailable_afterStop_replaysTargetWithoutClearing() {
        bridge.syncTarget(TARGET, true);
        bridge.onTargetConsumerUnavailable();
        bridge.syncTarget(TARGET, true);
        bridge.onTargetConsumerAvailable();

        bridge.syncTarget(TARGET, true);

        assertEquals(List.of("path", "path"), messageNames());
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
            : Map.of("id", requestId, "set", true, "target", List.of(target));
        return new PluginMessage("shortestpath", "currentTarget", data);
    }
}
