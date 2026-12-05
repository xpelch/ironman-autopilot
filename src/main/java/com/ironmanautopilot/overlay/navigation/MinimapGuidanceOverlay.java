package com.ironmanautopilot.overlay.navigation;

import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.GuidancePhaseResolver;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public final class MinimapGuidanceOverlay extends Overlay {
    private static final int[] MINIMAP_WIDGET_IDS = {
        InterfaceID.ToplevelOsrsStretch.MINIMAP,
        InterfaceID.ToplevelPreEoc.MINIMAP,
        InterfaceID.Toplevel.MINIMAP
    };

    private static final Color PATH_GLOW_COLOR = new Color(98, 234, 157, 90);
    private static final Color PATH_CORE_COLOR = new Color(138, 255, 192, 235);
    private static final Color TARGET_FILL_COLOR = new Color(98, 234, 157, 230);
    private static final Color TARGET_OUTLINE_COLOR = new Color(16, 26, 20, 220);
    private static final Color ARROW_GLOW_COLOR = new Color(93, 220, 255, 95);
    private static final Color ARROW_FILL_COLOR = new Color(93, 220, 255, 240);
    private static final Color ARROW_BORDER_COLOR = new Color(12, 24, 34, 235);

    private static final Stroke PATH_GLOW_STROKE =
        new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke PATH_CORE_STROKE =
        new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke ARROW_GLOW_STROKE =
        new BasicStroke(4.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke ARROW_BORDER_STROKE =
        new BasicStroke(1.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke TARGET_BORDER_STROKE = new BasicStroke(1.25f);

    private static final double TARGET_DOT_RADIUS_PIXELS = 4.0;

    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private final ScenePathfinder pathfinder;

    public MinimapGuidanceOverlay(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session,
            ScenePathfinder pathfinder) {
        this.client = Objects.requireNonNull(client, "client");
        this.config = Objects.requireNonNull(config, "config");
        this.session = Objects.requireNonNull(session, "session");
        this.pathfinder = Objects.requireNonNull(pathfinder, "pathfinder");

        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(PRIORITY_HIGH);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showMinimapGuidance()) {
            return null;
        }

        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase phase = GuidancePhaseResolver.resolve(
            view, target -> GuidancePhaseResolver.isInLoadedScene(client, target));
        if (phase == GuidancePhase.INACTIVE || phase == GuidancePhase.YIELDED_TO_QUEST_HELPER) {
            return null;
        }

        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);
        WorldLocation targetLocation = snapshot == null ? null : snapshot.getNavigationTarget().orElse(null);
        if (targetLocation == null) {
            return null;
        }

        Player localPlayer = client.getLocalPlayer();
        WorldView worldView = client.getTopLevelWorldView();
        if (localPlayer == null || worldView == null || localPlayer.getWorldLocation() == null) {
            return null;
        }

        Rectangle minimapBounds = resolveMinimapBounds();
        if (minimapBounds == null) {
            return null;
        }

        WorldPoint playerPoint = localPlayer.getWorldLocation();
        WorldPoint targetPoint = new WorldPoint(
            targetLocation.getWorldX(), targetLocation.getWorldY(), targetLocation.getPlane());

        Shape previousClip = graphics.getClip();
        Stroke previousStroke = graphics.getStroke();
        Color previousColor = graphics.getColor();
        Object previousAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            boolean inLoadedScene = GuidancePhaseResolver.isInLoadedScene(client, targetLocation);
            if (inLoadedScene && config.showBuiltInPath()) {
                renderMinimapPath(graphics, worldView, minimapBounds, playerPoint, targetPoint);
            }

            Point targetMinimapPoint = inLoadedScene ? projectToMinimap(worldView, targetPoint) : null;
            if (targetMinimapPoint != null
                    && MinimapArrowGeometry.isWithinMinimapCircle(minimapBounds, targetMinimapPoint)) {
                renderTargetMarker(graphics, targetMinimapPoint);
            } else {
                renderEdgeArrow(graphics, minimapBounds, playerPoint, targetPoint);
            }
        } finally {
            graphics.setClip(previousClip);
            graphics.setStroke(previousStroke);
            graphics.setColor(previousColor);
            if (previousAntialias != null) {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, previousAntialias);
            }
        }

        return null;
    }

    private void renderMinimapPath(
            Graphics2D graphics,
            WorldView worldView,
            Rectangle minimapBounds,
            WorldPoint playerPoint,
            WorldPoint targetPoint) {
        List<WorldPoint> path = pathfinder.resolvePath(worldView, playerPoint, targetPoint);
        if (path.size() < 2) {
            return;
        }

        Path2D.Double polyline = buildMinimapPolyline(worldView, path);
        if (polyline == null) {
            return;
        }

        Shape previousClip = graphics.getClip();
        Ellipse2D.Double minimapCircle = new Ellipse2D.Double(
            minimapBounds.x, minimapBounds.y, minimapBounds.width, minimapBounds.height);
        graphics.setClip(minimapCircle);
        try {
            graphics.setStroke(PATH_GLOW_STROKE);
            graphics.setColor(PATH_GLOW_COLOR);
            graphics.draw(polyline);

            graphics.setStroke(PATH_CORE_STROKE);
            graphics.setColor(PATH_CORE_COLOR);
            graphics.draw(polyline);
        } finally {
            graphics.setClip(previousClip);
        }
    }

    private Path2D.Double buildMinimapPolyline(WorldView worldView, List<WorldPoint> path) {
        Path2D.Double polyline = new Path2D.Double();
        boolean segmentStarted = false;
        int drawnSegments = 0;

        for (WorldPoint tile : path) {
            Point projected = projectToMinimap(worldView, tile);
            if (projected == null) {
                segmentStarted = false;
                continue;
            }

            if (!segmentStarted) {
                polyline.moveTo(projected.getX(), projected.getY());
                segmentStarted = true;
            } else {
                polyline.lineTo(projected.getX(), projected.getY());
                drawnSegments++;
            }
        }

        return drawnSegments > 0 ? polyline : null;
    }

    private Point projectToMinimap(WorldView worldView, WorldPoint tile) {
        LocalPoint localPoint = LocalPoint.fromWorld(worldView, tile);
        if (localPoint == null) {
            return null;
        }

        return Perspective.localToMinimap(client, localPoint);
    }

    private void renderTargetMarker(Graphics2D graphics, Point targetMinimapPoint) {
        double diameter = TARGET_DOT_RADIUS_PIXELS * 2.0;
        Ellipse2D.Double circle = new Ellipse2D.Double(
            targetMinimapPoint.getX() - TARGET_DOT_RADIUS_PIXELS,
            targetMinimapPoint.getY() - TARGET_DOT_RADIUS_PIXELS,
            diameter,
            diameter);

        graphics.setColor(TARGET_FILL_COLOR);
        graphics.fill(circle);
        graphics.setStroke(TARGET_BORDER_STROKE);
        graphics.setColor(TARGET_OUTLINE_COLOR);
        graphics.draw(circle);
    }

    private void renderEdgeArrow(
            Graphics2D graphics,
            Rectangle minimapBounds,
            WorldPoint playerPoint,
            WorldPoint targetPoint) {
        MinimapArrowGeometry.computeBearingRadians(playerPoint, targetPoint, client.getCameraYaw())
            .ifPresent(angle -> {
                Polygon arrow = MinimapArrowGeometry.createRimArrow(minimapBounds, angle);
                graphics.setStroke(ARROW_GLOW_STROKE);
                graphics.setColor(ARROW_GLOW_COLOR);
                graphics.draw(arrow);

                graphics.setColor(ARROW_FILL_COLOR);
                graphics.fill(arrow);

                graphics.setStroke(ARROW_BORDER_STROKE);
                graphics.setColor(ARROW_BORDER_COLOR);
                graphics.draw(arrow);
            });
    }

    private Rectangle resolveMinimapBounds() {
        for (int widgetId : MINIMAP_WIDGET_IDS) {
            Widget widget = client.getWidget(widgetId);
            if (widget == null || widget.isHidden()) {
                continue;
            }

            Rectangle bounds = widget.getBounds();
            if (bounds != null && bounds.width > 0 && bounds.height > 0) {
                return bounds;
            }
        }

        return null;
    }
}
