package com.ironmanautopilot.overlay;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.image.BufferedImage;
import java.util.Objects;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;

public final class WorldMapPinController {
    private static final String PIN_NAME = "Ironman Autopilot";

    private final WorldMapPointManager manager;
    private final BufferedImage icon;
    private WorldMapPoint ownedPin;

    public WorldMapPinController(WorldMapPointManager manager, BufferedImage icon) {
        this.manager = Objects.requireNonNull(manager, "manager");
        this.icon = Objects.requireNonNull(icon, "icon");
    }

    public void sync(SessionViewSnapshot view, boolean enabled) {
        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);
        if (!enabled || !view.isLoggedIn() || snapshot == null || snapshot.getNavigationTarget().isEmpty()) {
            clear();
            return;
        }

        WorldLocation target = snapshot.getNavigationTarget().orElseThrow();
        WorldPoint point = new WorldPoint(target.getWorldX(), target.getWorldY(), target.getPlane());
        String tooltip = snapshot.getActiveTask().orElseThrow().getTitle() + " — "
            + snapshot.getActiveStep().orElseThrow().getDescription();
        if (ownedPin != null && point.equals(ownedPin.getWorldPoint()) && tooltip.equals(ownedPin.getTooltip())) {
            return;
        }

        clear();
        WorldMapPoint pin = new WorldMapPoint(point, icon);
        pin.setName(PIN_NAME);
        pin.setTooltip(tooltip);
        pin.setSnapToEdge(true);
        pin.setJumpOnClick(true);
        manager.add(pin);
        ownedPin = pin;
    }

    public void clear() {
        if (ownedPin != null) {
            // WorldMapPoint has value equality; remove by identity to preserve other plugins' pins.
            manager.removeIf(point -> point == ownedPin);
            ownedPin = null;
        }
    }
}
