package com.ironmanautopilot.overlay;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;

public final class HintArrowController {
    private final Client client;
    private final SceneTargetTracker targets;
    private NPC ownedNpc;
    private WorldPoint ownedPoint;

    public HintArrowController(Client client, SceneTargetTracker targets) {
        this.client = Objects.requireNonNull(client, "client");
        this.targets = Objects.requireNonNull(targets, "targets");
    }

    public void sync(SessionViewSnapshot view, boolean enabled) {
        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);
        if (!enabled || !view.isLoggedIn() || snapshot == null || client.getGameState() != GameState.LOGGED_IN) {
            clear();
            return;
        }

        WorldView worldView = client.getTopLevelWorldView();
        NPC npc = findNpc(snapshot, worldView);
        if (npc != null) {
            setNpc(npc);
            return;
        }

        WorldPoint point = findObjectPoint(snapshot, worldView);
        if (point == null) {
            point = snapshot.getNavigationTarget()
                .map(target -> new WorldPoint(target.getWorldX(), target.getWorldY(), target.getPlane()))
                .orElse(null);
        }

        if (point == null) {
            clear();
        } else {
            setPoint(point);
        }
    }

    private NPC findNpc(AutopilotSnapshot snapshot, WorldView worldView) {
        if (worldView == null) {
            return null;
        }

        NPC fallback = null;
        for (NPC npc : targets.findNpcs(snapshot.getHighlightNpcIds())) {
            if (npc.getWorldView() != worldView) {
                continue;
            }

            WorldPoint location = npc.getWorldLocation();
            if (location != null && location.getPlane() == worldView.getPlane()) {
                return npc;
            }
            if (fallback == null) {
                fallback = npc;
            }
        }
        return fallback;
    }

    private WorldPoint findObjectPoint(AutopilotSnapshot snapshot, WorldView worldView) {
        if (worldView == null) {
            return null;
        }

        for (TileObject object : targets.findObjects(snapshot.getHighlightObjectIds())) {
            if (object.getWorldView() == worldView && object.getPlane() == worldView.getPlane()) {
                WorldPoint location = object.getWorldLocation();
                if (location != null) {
                    return location;
                }
            }
        }
        return null;
    }

    private void setNpc(NPC npc) {
        if (client.hasHintArrow() && client.getHintArrowNpc() == npc) {
            if (ownedNpc != npc) {
                dropOwnership();
            }
            return;
        }

        client.setHintArrow(npc);
        ownedNpc = npc;
        ownedPoint = null;
    }

    private void setPoint(WorldPoint point) {
        if (client.hasHintArrow() && point.equals(client.getHintArrowPoint())) {
            if (!point.equals(ownedPoint)) {
                dropOwnership();
            }
            return;
        }

        client.setHintArrow(point);
        ownedPoint = point;
        ownedNpc = null;
    }

    public void clear() {
        if (ownedNpc == null && ownedPoint == null) {
            return;
        }

        if (client.hasHintArrow() && ((ownedNpc != null && client.getHintArrowNpc() == ownedNpc)
                || (ownedPoint != null && ownedPoint.equals(client.getHintArrowPoint())))) {
            client.clearHintArrow();
        }
        dropOwnership();
    }

    private void dropOwnership() {
        ownedNpc = null;
        ownedPoint = null;
    }
}
