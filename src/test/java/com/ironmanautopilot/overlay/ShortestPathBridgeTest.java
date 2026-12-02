package com.ironmanautopilot.overlay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.WorldLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.events.PluginMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public final class ShortestPathBridgeTest {
    private static final Optional<WorldLocation> TARGET = Optional.of(new WorldLocation(3200, 3210, 2));

    private final List<PluginMessage> messages = new ArrayList<>();
    private final ShortestPathBridge bridge = new ShortestPathBridge(messages::add);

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

        assertEquals(2, messages.size());
        PluginMessage message = messages.get(1);
        assertEquals("shortestpath", message.getNamespace());
        assertEquals("clear", message.getName());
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
        bridge.clear();
        bridge.syncTarget(TARGET, true);

        assertEquals(List.of("path", "clear", "path"), List.of(
            messages.get(0).getName(),
            messages.get(1).getName(),
            messages.get(2).getName()));
        assertEquals(3, messages.size());
    }
}
