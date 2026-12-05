package com.ironmanautopilot.overlay.navigation;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.overlay.LoadedSceneGuidance;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.worldmap.WorldMap;
import net.runelite.api.worldmap.WorldMapData;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public final class WorldMapLineOverlay extends Overlay {
    private static final Color ROUTE_GLOW_COLOR = new Color(0, 217, 255, 90);
    private static final Color ROUTE_CORE_COLOR = new Color(112, 238, 255, 235);
    private static final Color DESTINATION_GLOW_COLOR = new Color(98, 234, 157, 110);
    private static final Color DESTINATION_RING_COLOR = new Color(98, 234, 157, 240);

    private static final Stroke ROUTE_GLOW_STROKE =
        new BasicStroke(5.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke ROUTE_CORE_STROKE =
        new BasicStroke(2.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke RING_GLOW_STROKE = new BasicStroke(4.5f);
    private static final Stroke RING_CORE_STROKE = new BasicStroke(2.0f);
    private static final double DESTINATION_RING_RADIUS_PIXELS = 7.0;

    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private final ScenePathfinder pathfinder;

    public WorldMapLineOverlay(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session) {
        this(client, config, session, new ScenePathfinder());
    }

    @Inject
    public WorldMapLineOverlay(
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
        if (!config.showWorldMapPin() || !config.showBuiltInPath()) {
            return null;
        }

        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase phase = LoadedSceneGuidance.resolvePhase(client, view);
        if (phase == GuidancePhase.INACTIVE || phase == GuidancePhase.YIELDED_TO_QUEST_HELPER) {
            return null;
        }

        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);
        WorldLocation targetLocation = snapshot == null ? null : snapshot.getNavigationTarget().orElse(null);
        if (targetLocation == null || !LoadedSceneGuidance.isInLoadedScene(client, targetLocation)) {
            return null;
        }

        Widget mapWidget = client.getWidget(InterfaceID.Worldmap.MAP_CONTAINER);
        WorldMap worldMap = client.getWorldMap();
        WorldView worldView = client.getTopLevelWorldView();
        if (mapWidget == null || mapWidget.isHidden() || worldMap == null || worldView == null) {
            return null;
        }

        Rectangle mapBounds = mapWidget.getBounds();
        WorldMapLineProjection.MapViewport viewport = new WorldMapLineProjection.MapViewport(
            worldMap.getWorldMapPosition(), worldMap.getWorldMapZoom(), mapBounds);
        if (!viewport.isValid()) {
            return null;
        }

        Player localPlayer = client.getLocalPlayer();
        WorldPoint playerPoint = localPlayer == null ? null : localPlayer.getWorldLocation();
        if (playerPoint == null) {
            return null;
        }

        WorldPoint targetPoint = new WorldPoint(
            targetLocation.getWorldX(), targetLocation.getWorldY(), targetLocation.getPlane());
        WorldMapData mapData = worldMap.getWorldMapData();
        if (mapData == null
                || !mapData.surfaceContainsPosition(playerPoint.getX(), playerPoint.getY())
                || !mapData.surfaceContainsPosition(targetPoint.getX(), targetPoint.getY())) {
            return null;
        }

        // Draw only real collision-avoiding walkable paths on the World Map (never straight crow-flies lines).
        List<WorldPoint> path = pathfinder.resolvePath(worldView, playerPoint, targetPoint);
        if (path.size() < 2) {
            return null;
        }

        Path2D.Double routePolyline = buildWorldMapPolyline(path, mapData, viewport);
        Point targetPixel = WorldMapLineProjection.project(path.get(path.size() - 1), viewport).orElse(null);
        if (routePolyline == null || targetPixel == null) {
            return null;
        }

        drawRoute(graphics, mapBounds, routePolyline, targetPixel);
        return null;
    }

    private static Path2D.Double buildWorldMapPolyline(
            List<WorldPoint> path,
            WorldMapData mapData,
            WorldMapLineProjection.MapViewport viewport) {
        Path2D.Double polyline = new Path2D.Double();
        boolean started = false;
        int segmentCount = 0;

        for (WorldPoint tile : path) {
            if (!mapData.surfaceContainsPosition(tile.getX(), tile.getY())) {
                started = false;
                continue;
            }

            Point pixel = WorldMapLineProjection.project(tile, viewport).orElse(null);
            if (pixel == null) {
                started = false;
                continue;
            }

            if (!started) {
                polyline.moveTo(pixel.getX(), pixel.getY());
                started = true;
            } else {
                polyline.lineTo(pixel.getX(), pixel.getY());
                segmentCount++;
            }
        }

        return segmentCount > 0 ? polyline : null;
    }

    private static void drawRoute(
            Graphics2D graphics,
            Rectangle mapBounds,
            Path2D.Double routePolyline,
            Point targetPixel) {
        Shape previousClip = graphics.getClip();
        Stroke previousStroke = graphics.getStroke();
        Color previousColor = graphics.getColor();
        Object previousAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        try {
            graphics.setClip(mapBounds);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            graphics.setStroke(ROUTE_GLOW_STROKE);
            graphics.setColor(ROUTE_GLOW_COLOR);
            graphics.draw(routePolyline);

            graphics.setStroke(ROUTE_CORE_STROKE);
            graphics.setColor(ROUTE_CORE_COLOR);
            graphics.draw(routePolyline);

            double diameter = DESTINATION_RING_RADIUS_PIXELS * 2.0;
            Ellipse2D.Double destinationRing = new Ellipse2D.Double(
                targetPixel.getX() - DESTINATION_RING_RADIUS_PIXELS,
                targetPixel.getY() - DESTINATION_RING_RADIUS_PIXELS,
                diameter,
                diameter);
            graphics.setStroke(RING_GLOW_STROKE);
            graphics.setColor(DESTINATION_GLOW_COLOR);
            graphics.draw(destinationRing);

            graphics.setStroke(RING_CORE_STROKE);
            graphics.setColor(DESTINATION_RING_COLOR);
            graphics.draw(destinationRing);
        } finally {
            graphics.setClip(previousClip);
            graphics.setStroke(previousStroke);
            graphics.setColor(previousColor);
            if (previousAntialias != null) {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, previousAntialias);
            }
        }
    }
}
