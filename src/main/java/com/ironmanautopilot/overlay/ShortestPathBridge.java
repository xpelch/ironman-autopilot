package com.ironmanautopilot.overlay;

import com.google.inject.Inject;
import com.ironmanautopilot.model.WorldLocation;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.PluginMessage;

public final class ShortestPathBridge {
    private static final String NAMESPACE = "shortestpath";
    private static final String ACTION_PATH = "path";
    private static final String ACTION_CLEAR = "clear";
    private static final String KEY_TARGET = "target";

    private final PluginMessagePublisher publisher;
    private Optional<WorldLocation> lastSentTarget = Optional.empty();

    @Inject
    public ShortestPathBridge(EventBus eventBus) {
        this(Objects.requireNonNull(eventBus, "eventBus")::post);
    }

    public ShortestPathBridge(PluginMessagePublisher publisher) {
        this.publisher = Objects.requireNonNull(publisher, "publisher");
    }

    public void syncTarget(Optional<WorldLocation> target, boolean enabled) {
        Objects.requireNonNull(target, "target");

        if (!enabled || target.isEmpty()) {
            clear();
            return;
        }

        if (target.equals(lastSentTarget)) {
            return;
        }

        WorldLocation location = target.orElseThrow();
        WorldPoint point = new WorldPoint(location.getWorldX(), location.getWorldY(), location.getPlane());
        publisher.publish(new PluginMessage(NAMESPACE, ACTION_PATH, Map.of(KEY_TARGET, point)));
        lastSentTarget = target;
    }

    public void clear() {
        if (lastSentTarget.isEmpty()) {
            return;
        }

        lastSentTarget = Optional.empty();
        publisher.publish(new PluginMessage(NAMESPACE, ACTION_CLEAR));
    }
}
