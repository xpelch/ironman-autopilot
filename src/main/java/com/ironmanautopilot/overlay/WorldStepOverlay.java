package com.ironmanautopilot.overlay;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.GuidancePhaseResolver;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.overlay.navigation.ScenePathfinder;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;

public final class WorldStepOverlay extends Overlay {
    private static final Color NPC_HIGHLIGHT_COLOR = new Color(93, 220, 255);
    private static final Color OBJECT_HIGHLIGHT_COLOR = new Color(255, 209, 102);
    private static final Color TILE_HIGHLIGHT_COLOR = new Color(98, 234, 157);
    private static final Color HIGHLIGHT_FILL = new Color(0, 0, 0, 50);
    private static final Color FLOOR_PATH_GLOW_COLOR = new Color(98, 234, 157, 75);
    private static final Color FLOOR_PATH_CORE_COLOR = new Color(146, 255, 200, 225);
    private static final Color LABEL_TEXT_COLOR = new Color(255, 244, 196);
    private static final Color CHEVRON_FILL_COLOR = new Color(255, 209, 102, 235);
    private static final Color CHEVRON_OUTLINE_COLOR = new Color(20, 20, 20, 235);

    private static final Stroke OUTLINE = new BasicStroke(2);
    private static final Stroke FLOOR_PATH_GLOW_STROKE =
        new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke FLOOR_PATH_CORE_STROKE =
        new BasicStroke(2.25f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Stroke CHEVRON_OUTLINE_STROKE =
        new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private static final int MODEL_OUTLINE_WIDTH = 3;
    private static final int MODEL_OUTLINE_FEATHER = 2;
    private static final int NPC_LABEL_HEIGHT_OFFSET = 40;
    private static final int NPC_CHEVRON_HEIGHT_OFFSET = 64;
    private static final int OBJECT_LABEL_HEIGHT = 120;
    private static final int OBJECT_CHEVRON_HEIGHT = 148;
    private static final int TILE_LABEL_HEIGHT = 60;
    private static final int TILE_CHEVRON_HEIGHT = 86;
    private static final int CHEVRON_HALF_WIDTH = 8;
    private static final int CHEVRON_TIP_DROP = 7;
    private static final int CHEVRON_THICKNESS = 5;
    private static final double CHEVRON_BOUNCE_SPEED = 0.14;
    private static final double CHEVRON_BOUNCE_AMPLITUDE_PIXELS = 5.0;

    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private final SceneTargetTracker targets;
    private final ModelOutlineRenderer modelOutlineRenderer;
    private final ScenePathfinder pathfinder;

    public WorldStepOverlay(Client client, AutopilotSession session, SceneTargetTracker targets) {
        this(client, null, session, targets, null, null);
    }

    @Inject
    public WorldStepOverlay(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session,
            SceneTargetTracker targets,
            ModelOutlineRenderer modelOutlineRenderer,
            ScenePathfinder pathfinder) {
        this.client = Objects.requireNonNull(client, "client");
        this.config = config;
        this.session = Objects.requireNonNull(session, "session");
        this.targets = Objects.requireNonNull(targets, "targets");
        this.modelOutlineRenderer = modelOutlineRenderer;
        this.pathfinder = pathfinder;

        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_SCENE);
        setPriority(PRIORITY_MED);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase phase = GuidancePhaseResolver.resolve(
            view, target -> GuidancePhaseResolver.isInLoadedScene(client, target));
        if (phase == GuidancePhase.INACTIVE || phase == GuidancePhase.YIELDED_TO_QUEST_HELPER) {
            return null;
        }

        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);
        WorldView worldView = client.getTopLevelWorldView();
        if (snapshot == null || worldView == null) {
            return null;
        }

        WorldLocation navigationTarget = snapshot.getNavigationTarget().orElse(null);
        renderFloorPath(graphics, worldView, navigationTarget);
        NPC primaryNpc = renderNpcs(graphics, worldView, snapshot);
        TileObject primaryObject = renderObjects(graphics, worldView, snapshot);
        LocalPoint targetLocalPoint = renderTargetTile(graphics, worldView, navigationTarget);

        StepDefinition activeStep = snapshot.getActiveStep().orElse(null);
        if (activeStep != null) {
            renderPrimaryIndicators(
                graphics, worldView, activeStep, primaryNpc, primaryObject, targetLocalPoint);
        }

        return null;
    }

    private void renderFloorPath(
            Graphics2D graphics, WorldView worldView, WorldLocation navigationTarget) {
        if (pathfinder == null || navigationTarget == null) {
            return;
        }

        if (config != null && !config.showBuiltInPath()) {
            return;
        }

        if (!GuidancePhaseResolver.isInLoadedScene(client, navigationTarget)
                || !hasTileHeightData(worldView)) {
            return;
        }

        Player localPlayer = client.getLocalPlayer();
        if (localPlayer == null || localPlayer.getWorldLocation() == null) {
            return;
        }

        WorldPoint targetPoint = new WorldPoint(
            navigationTarget.getWorldX(),
            navigationTarget.getWorldY(),
            navigationTarget.getPlane());
        List<WorldPoint> path =
            pathfinder.resolvePath(worldView, localPlayer.getWorldLocation(), targetPoint);
        if (path.size() < 2) {
            return;
        }

        Path2D.Double floorLine = buildFloorPolyline(worldView, path);
        if (floorLine == null) {
            return;
        }

        Stroke previousStroke = graphics.getStroke();
        Color previousColor = graphics.getColor();
        Object previousAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            graphics.setStroke(FLOOR_PATH_GLOW_STROKE);
            graphics.setColor(FLOOR_PATH_GLOW_COLOR);
            graphics.draw(floorLine);

            graphics.setStroke(FLOOR_PATH_CORE_STROKE);
            graphics.setColor(FLOOR_PATH_CORE_COLOR);
            graphics.draw(floorLine);
        } finally {
            graphics.setStroke(previousStroke);
            graphics.setColor(previousColor);
            if (previousAntialias != null) {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, previousAntialias);
            }
        }
    }

    private Path2D.Double buildFloorPolyline(WorldView worldView, List<WorldPoint> path) {
        Path2D.Double polyline = new Path2D.Double();
        boolean segmentStarted = false;
        int drawnSegments = 0;
        int plane = worldView.getPlane();

        for (WorldPoint tile : path) {
            LocalPoint localPoint = LocalPoint.fromWorld(worldView, tile);
            Point canvasPoint = localPoint == null
                ? null
                : Perspective.localToCanvas(client, localPoint, plane);
            if (canvasPoint == null) {
                segmentStarted = false;
                continue;
            }

            if (!segmentStarted) {
                polyline.moveTo(canvasPoint.getX(), canvasPoint.getY());
                segmentStarted = true;
            } else {
                polyline.lineTo(canvasPoint.getX(), canvasPoint.getY());
                drawnSegments++;
            }
        }

        return drawnSegments > 0 ? polyline : null;
    }

    private NPC renderNpcs(Graphics2D graphics, WorldView worldView, AutopilotSnapshot snapshot) {
        NPC primaryNpc = null;
        for (NPC npc : targets.findNpcs(snapshot.getHighlightNpcIds())) {
            if (npc.getWorldView() != worldView) {
                continue;
            }

            WorldPoint location = npc.getWorldLocation();
            if (location == null || location.getPlane() == worldView.getPlane()) {
                if (primaryNpc == null) {
                    primaryNpc = npc;
                }

                if (modelOutlineRenderer != null) {
                    modelOutlineRenderer.drawOutline(
                        npc, MODEL_OUTLINE_WIDTH, NPC_HIGHLIGHT_COLOR, MODEL_OUTLINE_FEATHER);
                } else {
                    renderShape(graphics, npc.getConvexHull(), NPC_HIGHLIGHT_COLOR);
                }
            }
        }

        return primaryNpc;
    }

    private TileObject renderObjects(
            Graphics2D graphics, WorldView worldView, AutopilotSnapshot snapshot) {
        TileObject primaryObject = null;
        for (TileObject object : targets.findObjects(snapshot.getHighlightObjectIds())) {
            if (object.getWorldView() == worldView && object.getPlane() == worldView.getPlane()) {
                if (primaryObject == null) {
                    primaryObject = object;
                }

                if (modelOutlineRenderer != null) {
                    modelOutlineRenderer.drawOutline(
                        object, MODEL_OUTLINE_WIDTH, OBJECT_HIGHLIGHT_COLOR, MODEL_OUTLINE_FEATHER);
                } else {
                    renderShape(graphics, object.getClickbox(), OBJECT_HIGHLIGHT_COLOR);
                }
            }
        }

        return primaryObject;
    }

    private LocalPoint renderTargetTile(
            Graphics2D graphics, WorldView worldView, WorldLocation target) {
        if (target == null || target.getPlane() != worldView.getPlane()) {
            return null;
        }

        WorldPoint point =
            new WorldPoint(target.getWorldX(), target.getWorldY(), target.getPlane());
        LocalPoint localPoint = LocalPoint.fromWorld(worldView, point);
        if (localPoint != null) {
            renderShape(
                graphics,
                Perspective.getCanvasTilePoly(client, localPoint),
                TILE_HIGHLIGHT_COLOR);
        }

        return localPoint;
    }

    private void renderPrimaryIndicators(
            Graphics2D graphics,
            WorldView worldView,
            StepDefinition step,
            NPC primaryNpc,
            TileObject primaryObject,
            LocalPoint targetLocalPoint) {
        String label = resolveActionLabel(step);

        if (primaryNpc != null) {
            Point textLocation = primaryNpc.getCanvasTextLocation(
                graphics, label, primaryNpc.getLogicalHeight() + NPC_LABEL_HEIGHT_OFFSET);
            renderLabel(graphics, textLocation, label);
            renderBouncingChevron(
                graphics,
                worldView,
                primaryNpc.getLocalLocation(),
                primaryNpc.getLogicalHeight() + NPC_CHEVRON_HEIGHT_OFFSET);
            return;
        }

        if (primaryObject != null) {
            Point textLocation = primaryObject.getCanvasTextLocation(
                graphics, label, OBJECT_LABEL_HEIGHT);
            renderLabel(graphics, textLocation, label);
            renderBouncingChevron(
                graphics,
                worldView,
                primaryObject.getLocalLocation(),
                OBJECT_CHEVRON_HEIGHT);
            return;
        }

        if (targetLocalPoint != null && hasTileHeightData(worldView)) {
            Point textLocation = Perspective.getCanvasTextLocation(
                client, graphics, targetLocalPoint, label, TILE_LABEL_HEIGHT);
            renderLabel(graphics, textLocation, label);
            renderBouncingChevron(graphics, worldView, targetLocalPoint, TILE_CHEVRON_HEIGHT);
        }
    }

    private void renderBouncingChevron(
            Graphics2D graphics,
            WorldView worldView,
            LocalPoint anchorLocalPoint,
            int zOffset) {
        if (anchorLocalPoint == null || !hasTileHeightData(worldView)) {
            return;
        }

        Point canvasPoint = Perspective.localToCanvas(
            client, anchorLocalPoint, worldView.getPlane(), zOffset);
        if (canvasPoint == null) {
            return;
        }

        int bounceOffset = (int) Math.round(
            Math.sin(client.getGameCycle() * CHEVRON_BOUNCE_SPEED)
                * CHEVRON_BOUNCE_AMPLITUDE_PIXELS);
        Polygon chevron = createDownwardChevron(
            canvasPoint.getX(), canvasPoint.getY() + bounceOffset);

        Stroke previousStroke = graphics.getStroke();
        Color previousColor = graphics.getColor();
        Object previousAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        try {
            graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(CHEVRON_FILL_COLOR);
            graphics.fill(chevron);
            graphics.setStroke(CHEVRON_OUTLINE_STROKE);
            graphics.setColor(CHEVRON_OUTLINE_COLOR);
            graphics.draw(chevron);
        } finally {
            graphics.setStroke(previousStroke);
            graphics.setColor(previousColor);
            if (previousAntialias != null) {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, previousAntialias);
            }
        }
    }

    static String resolveActionLabel(StepDefinition step) {
        return step.getAction()
            .map(String::trim)
            .filter(action -> !action.isEmpty())
            .orElseGet(() -> defaultStepLabel(step.getType()));
    }

    private static String defaultStepLabel(StepType stepType) {
        switch (stepType) {
            case GO_TO:
                return "Go here";
            case TALK_TO_NPC:
                return "Talk";
            case INTERACT_OBJECT:
                return "Interact";
            case WITHDRAW_BANK:
                return "Bank";
            case BUY_SHOP:
                return "Buy";
            case DO_QUEST:
                return "Quest";
            case SKILL_UNTIL:
                return "Train";
            case NOTE:
                return "Target";
            default:
                throw new IllegalArgumentException("Unsupported step type: " + stepType);
        }
    }

    private static Polygon createDownwardChevron(int tipX, int tipY) {
        int[] xPoints = {
            tipX,
            tipX - CHEVRON_HALF_WIDTH,
            tipX - CHEVRON_HALF_WIDTH,
            tipX,
            tipX + CHEVRON_HALF_WIDTH,
            tipX + CHEVRON_HALF_WIDTH
        };
        int[] yPoints = {
            tipY,
            tipY - CHEVRON_TIP_DROP,
            tipY - CHEVRON_TIP_DROP - CHEVRON_THICKNESS,
            tipY - CHEVRON_THICKNESS,
            tipY - CHEVRON_TIP_DROP - CHEVRON_THICKNESS,
            tipY - CHEVRON_TIP_DROP
        };
        return new Polygon(xPoints, yPoints, xPoints.length);
    }

    private static void renderLabel(Graphics2D graphics, Point textLocation, String label) {
        if (textLocation != null && label != null && !label.isEmpty()) {
            OverlayUtil.renderTextLocation(graphics, textLocation, label, LABEL_TEXT_COLOR);
        }
    }

    private static boolean hasTileHeightData(WorldView worldView) {
        return worldView.getTileHeights() != null && worldView.getTileSettings() != null;
    }

    private static void renderShape(Graphics2D graphics, Shape shape, Color color) {
        if (shape != null) {
            OverlayUtil.renderPolygon(graphics, shape, color, HIGHLIGHT_FILL, OUTLINE);
        }
    }
}
