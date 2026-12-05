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
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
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
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public final class MinimapGuidanceOverlay extends Overlay {
    private static final int[] MINIMAP_WIDGET_IDS = {
        InterfaceID.ToplevelOsrsStretch.MINIMAP,
        InterfaceID.ToplevelPreEoc.MINIMAP,
        InterfaceID.Toplevel.MINIMAP
    };

    private static final Color PATH_GLOW_COLOR = new Color(0, 217, 255, 85);
    private static final Color PATH_CORE_COLOR = new Color(102, 238, 255, 235);
    private static final Color ARROW_OUTLINE_COLOR = Color.BLACK;
    private static final Color ARROW_CORE_COLOR = new Color(0, 217, 255);

    private static final Stroke PATH_GLOW_STROKE =
        new BasicStroke(4.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke PATH_CORE_STROKE =
        new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke ARROW_OUTLINE_STROKE =
        new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke ARROW_CORE_STROKE =
        new BasicStroke(3.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private static final double TARGET_ARROW_TOP_OFFSET = 22.0;
    private static final double TARGET_ARROW_TIP_OFFSET = 10.0;
    // Matches OSRS's native yellow hint arrow blink cadence (~300ms on / ~300ms off at 50 cycles/sec).
    private static final int ARROW_BLINK_HALF_PERIOD_CYCLES = 15;
    private static final int HINT_ARROW_SPRITE_ARCHIVE = SpriteID.HEADICONS_HINT;
    private static final int HINT_ARROW_SPRITE_FILE = 0;

    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private final ScenePathfinder pathfinder;
    private final SpriteManager spriteManager;
    private final BufferedImage targetStarIcon;

    public MinimapGuidanceOverlay(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session,
            ScenePathfinder pathfinder) {
        this(client, config, session, pathfinder, null);
    }

    @Inject
    public MinimapGuidanceOverlay(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session,
            ScenePathfinder pathfinder,
            SpriteManager spriteManager) {
        this.client = Objects.requireNonNull(client, "client");
        this.config = Objects.requireNonNull(config, "config");
        this.session = Objects.requireNonNull(session, "session");
        this.pathfinder = Objects.requireNonNull(pathfinder, "pathfinder");
        this.spriteManager = spriteManager;
        this.targetStarIcon = GuidanceMarkerIcons.createTargetStarIcon();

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
        GuidancePhase phase = LoadedSceneGuidance.resolvePhase(client, view);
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

            boolean inLoadedScene = LoadedSceneGuidance.isInLoadedScene(client, targetLocation);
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
        int drawX = targetMinimapPoint.getX() - targetStarIcon.getWidth() / 2;
        int drawY = targetMinimapPoint.getY() - targetStarIcon.getHeight() / 2;
        graphics.drawImage(targetStarIcon, drawX, drawY, null);

        if (!isArrowBlinkVisible()) {
            return;
        }

        BufferedImage cacheArrow = resolveHintArrowSprite();
        if (cacheArrow != null) {
            int arrowX = targetMinimapPoint.getX() - cacheArrow.getWidth() / 2;
            int arrowY = targetMinimapPoint.getY() - cacheArrow.getHeight() - 6;
            graphics.drawImage(cacheArrow, arrowX, arrowY, null);
            return;
        }

        Line2D.Double downShaft = new Line2D.Double(
            targetMinimapPoint.getX(),
            targetMinimapPoint.getY() - TARGET_ARROW_TOP_OFFSET,
            targetMinimapPoint.getX(),
            targetMinimapPoint.getY() - TARGET_ARROW_TIP_OFFSET);
        drawQuestStyleArrow(graphics, downShaft);
    }

    private void renderEdgeArrow(
            Graphics2D graphics,
            Rectangle minimapBounds,
            WorldPoint playerPoint,
            WorldPoint targetPoint) {
        if (!isArrowBlinkVisible()) {
            return;
        }

        MinimapArrowGeometry.computeBearingRadians(playerPoint, targetPoint, client.getCameraYaw())
            .ifPresent(angle -> {
                Line2D.Double shaft = MinimapArrowGeometry.createRimArrowShaft(minimapBounds, angle);
                BufferedImage cacheArrow = resolveHintArrowSprite();
                if (cacheArrow != null) {
                    drawRotatedSpriteArrow(graphics, cacheArrow, shaft, angle);
                } else {
                    drawQuestStyleArrow(graphics, shaft);
                }
            });
    }

    private boolean isArrowBlinkVisible() {
        return Math.floorMod(client.getGameCycle() / ARROW_BLINK_HALF_PERIOD_CYCLES, 2) == 0;
    }

    private BufferedImage resolveHintArrowSprite() {
        return spriteManager == null
            ? null
            : spriteManager.getSprite(HINT_ARROW_SPRITE_ARCHIVE, HINT_ARROW_SPRITE_FILE);
    }

    private static void drawRotatedSpriteArrow(
            Graphics2D graphics,
            BufferedImage arrowSprite,
            Line2D.Double shaft,
            double screenAngleRadians) {
        double centerX = (shaft.x1 + shaft.x2) / 2.0;
        double centerY = (shaft.y1 + shaft.y2) / 2.0;
        AffineTransform previousTransform = graphics.getTransform();
        try {
            // OSRS HEADICONS_HINT (archive 441, file 0) points downward (+pi/2); rotate to match screen bearing.
            graphics.translate(centerX, centerY);
            graphics.rotate(screenAngleRadians - Math.PI / 2.0);
            graphics.drawImage(
                arrowSprite,
                -arrowSprite.getWidth() / 2,
                -arrowSprite.getHeight() / 2,
                null);
        } finally {
            graphics.setTransform(previousTransform);
        }
    }

    private static void drawQuestStyleArrow(Graphics2D graphics, Line2D.Double shaft) {
        Polygon head = GuidanceMarkerIcons.createArrowHeadPolygon(shaft.x1, shaft.y1, shaft.x2, shaft.y2);

        graphics.setColor(ARROW_OUTLINE_COLOR);
        graphics.setStroke(ARROW_OUTLINE_STROKE);
        graphics.draw(shaft);
        graphics.draw(head);
        graphics.fill(head);

        graphics.setColor(ARROW_CORE_COLOR);
        graphics.setStroke(ARROW_CORE_STROKE);
        graphics.draw(shaft);
        graphics.draw(head);
        graphics.fill(head);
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
