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
import java.awt.geom.Line2D;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.worldmap.WorldMap;
import net.runelite.api.worldmap.WorldMapData;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public final class WorldMapLineOverlay extends Overlay {
    private static final float[] ROUTE_DASH_PATTERN = {8.0f, 6.0f};
    private static final Color ROUTE_GLOW_COLOR = new Color(93, 220, 255, 85);
    private static final Color ROUTE_CORE_COLOR = new Color(140, 238, 255, 235);
    private static final Color DESTINATION_GLOW_COLOR = new Color(98, 234, 157, 110);
    private static final Color DESTINATION_RING_COLOR = new Color(98, 234, 157, 240);

    private static final Stroke ROUTE_GLOW_STROKE = new BasicStroke(
        5.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10.0f, ROUTE_DASH_PATTERN, 0.0f);
    private static final Stroke ROUTE_CORE_STROKE = new BasicStroke(
        2.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 10.0f, ROUTE_DASH_PATTERN, 0.0f);
    private static final Stroke RING_GLOW_STROKE = new BasicStroke(4.5f);
    private static final Stroke RING_CORE_STROKE = new BasicStroke(2.0f);
    private static final double DESTINATION_RING_RADIUS_PIXELS = 7.0;

    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;

    @Inject
    public WorldMapLineOverlay(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session) {
        this.client = Objects.requireNonNull(client, "client");
        this.config = Objects.requireNonNull(config, "config");
        this.session = Objects.requireNonNull(session, "session");

        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(PRIORITY_HIGH);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showWorldMapPin()) {
            return null;
        }

        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase phase = LoadedSceneGuidance.resolvePhase(client, view);
        if (phase == GuidancePhase.INACTIVE || phase == GuidancePhase.YIELDED_TO_QUEST_HELPER) {
            return null;
        }

        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);
        WorldLocation targetLocation = snapshot == null ? null : snapshot.getNavigationTarget().orElse(null);
        if (targetLocation == null) {
            return null;
        }

        Widget mapWidget = client.getWidget(InterfaceID.Worldmap.MAP_CONTAINER);
        WorldMap worldMap = client.getWorldMap();
        if (mapWidget == null || mapWidget.isHidden() || worldMap == null) {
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

        Point playerPixel = WorldMapLineProjection.project(playerPoint, viewport).orElse(null);
        Point targetPixel = WorldMapLineProjection.project(targetPoint, viewport).orElse(null);
        if (playerPixel == null || targetPixel == null) {
            return null;
        }

        drawRoute(graphics, mapBounds, playerPixel, targetPixel);
        return null;
    }

    private static void drawRoute(
            Graphics2D graphics,
            Rectangle mapBounds,
            Point playerPixel,
            Point targetPixel) {
        Shape previousClip = graphics.getClip();
        Stroke previousStroke = graphics.getStroke();
        Color previousColor = graphics.getColor();
        Object previousAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        try {
            graphics.setClip(mapBounds);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Line2D.Double routeLine = new Line2D.Double(
                playerPixel.getX(), playerPixel.getY(), targetPixel.getX(), targetPixel.getY());
            graphics.setStroke(ROUTE_GLOW_STROKE);
            graphics.setColor(ROUTE_GLOW_COLOR);
            graphics.draw(routeLine);

            graphics.setStroke(ROUTE_CORE_STROKE);
            graphics.setColor(ROUTE_CORE_COLOR);
            graphics.draw(routeLine);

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
