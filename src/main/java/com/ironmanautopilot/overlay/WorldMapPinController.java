package com.ironmanautopilot.overlay;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.image.BufferedImage;
import java.util.Objects;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;

public final class WorldMapPinController {
    private static final String PIN_NAME = "Ironman Autopilot";

    private final WorldMapPointManager manager;
    private BufferedImage icon;
    private BufferedImage edgeSnapIcon;
    private Point imagePoint;
    private WorldMapPoint ownedPin;

    public WorldMapPinController(WorldMapPointManager manager, BufferedImage icon) {
        this(manager, icon, icon, null);
    }

    public WorldMapPinController(
            WorldMapPointManager manager,
            BufferedImage pinIcon,
            BufferedImage edgeSnapIcon) {
        this(
            manager,
            pinIcon,
            edgeSnapIcon,
            new Point(pinIcon.getWidth() / 2, pinIcon.getHeight()));
    }

    private WorldMapPinController(
            WorldMapPointManager manager,
            BufferedImage icon,
            BufferedImage edgeSnapIcon,
            Point imagePoint) {
        this.manager = Objects.requireNonNull(manager, "manager");
        this.icon = Objects.requireNonNull(icon, "icon");
        this.edgeSnapIcon = Objects.requireNonNull(edgeSnapIcon, "edgeSnapIcon");
        this.imagePoint = imagePoint;
    }

    public void updateIcons(BufferedImage newPinIcon, BufferedImage newEdgeSnapIcon) {
        this.icon = Objects.requireNonNull(newPinIcon, "newPinIcon");
        this.edgeSnapIcon = Objects.requireNonNull(newEdgeSnapIcon, "newEdgeSnapIcon");
        this.imagePoint = new Point(newPinIcon.getWidth() / 2, newPinIcon.getHeight());
        if (ownedPin != null) {
            if (ownedPin.isCurrentlyEdgeSnapped()) {
                ownedPin.setImage(edgeSnapIcon);
                ownedPin.setImagePoint(null);
            } else {
                ownedPin.setImage(icon);
                ownedPin.setImagePoint(imagePoint);
            }
        }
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
        WorldMapPoint pin = createWorldMapPoint(point, tooltip);
        manager.add(pin);
        ownedPin = pin;
    }

    private WorldMapPoint createWorldMapPoint(WorldPoint point, String tooltip) {
        WorldMapPoint pin = new WorldMapPoint(point, icon) {
            @Override
            public void onEdgeSnap() {
                setImage(edgeSnapIcon);
                setImagePoint(null);
            }

            @Override
            public void onEdgeUnsnap() {
                setImage(icon);
                setImagePoint(imagePoint);
            }
        };
        pin.setName(PIN_NAME);
        pin.setTooltip(tooltip);
        pin.setImagePoint(imagePoint);
        pin.setSnapToEdge(true);
        pin.setJumpOnClick(true);
        return pin;
    }

    public void clear() {
        if (ownedPin != null) {
            // WorldMapPoint has value equality; remove by identity to preserve other plugins' pins.
            manager.removeIf(point -> point == ownedPin);
            ownedPin = null;
        }
    }
}
