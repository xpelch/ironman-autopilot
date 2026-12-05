package com.ironmanautopilot.overlay;

import com.google.inject.Inject;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AutopilotSession;

import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Perspective;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.Stroke;

public final class WorldStepOverlay extends Overlay {
    private static final Color NPC_HIGHLIGHT_COLOR = new Color(93, 220, 255);
    private static final Color OBJECT_HIGHLIGHT_COLOR = new Color(255, 209, 102);
    private static final Color TILE_HIGHLIGHT_COLOR = new Color(98, 234, 157);
    private static final Color HIGHLIGHT_FILL = new Color(0, 0, 0, 50);
    private static final Stroke OUTLINE = new BasicStroke(2);

    private final Client client;
    private final AutopilotSession session;
    private final SceneTargetTracker targets;

    @Inject
    public WorldStepOverlay(Client client, AutopilotSession session, SceneTargetTracker targets) {
        this.client = client;
        this.session = session;
        this.targets = targets;

        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_SCENE);
        setPriority(PRIORITY_MED);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        AutopilotSnapshot snapshot = session.getLatestSnapshot().orElse(null);

        if (session.isGuidancePaused() || snapshot == null) {
            return null;
        }

        WorldView worldView = client.getTopLevelWorldView();

        if (worldView == null) {
            return null;
        }

        renderNpcs(graphics, worldView, snapshot);
        renderObjects(graphics, worldView, snapshot);
        snapshot.getNavigationTarget()
                .ifPresent(target -> renderTarget(graphics, worldView, target));
        return null;
    }

    private void renderNpcs(Graphics2D graphics, WorldView worldView, AutopilotSnapshot snapshot) {
        for (NPC npc : targets.findNpcs(snapshot.getHighlightNpcIds())) {
            if (npc.getWorldView() != worldView) {
                continue;
            }

            WorldPoint location = npc.getWorldLocation();

            if (location == null || location.getPlane() == worldView.getPlane()) {
                renderShape(graphics, npc.getConvexHull(), NPC_HIGHLIGHT_COLOR);
            }
        }
    }

    private void renderObjects(
            Graphics2D graphics, WorldView worldView, AutopilotSnapshot snapshot) {
        for (TileObject object : targets.findObjects(snapshot.getHighlightObjectIds())) {
            if (object.getWorldView() == worldView && object.getPlane() == worldView.getPlane()) {
                renderShape(graphics, object.getClickbox(), OBJECT_HIGHLIGHT_COLOR);
            }
        }
    }

    private void renderTarget(Graphics2D graphics, WorldView worldView, WorldLocation target) {
        if (target.getPlane() != worldView.getPlane()) {
            return;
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
    }

    private static void renderShape(Graphics2D graphics, Shape shape, Color color) {
        if (shape != null) {
            OverlayUtil.renderPolygon(graphics, shape, color, HIGHLIGHT_FILL, OUTLINE);
        }
    }
}
