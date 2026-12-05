package com.ironmanautopilot.overlay;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HintArrowType;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

public final class HintArrowController {
    private static final int MIN_ANCHOR_RADIUS = 24;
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
        if (!enabled || view.isGuidancePaused() || !view.isLoggedIn() || snapshot == null
                || snapshot.isGuidanceYieldedToQuestHelper()
                || client.getGameState() != GameState.LOGGED_IN) {
            clear();
            return;
        }

        if (client.hasHintArrow() && !ownsCurrentArrow()) {
            dropOwnership();
            return;
        }

        WorldView worldView = client.getTopLevelWorldView();
        if (worldView == null) {
            clear();
            return;
        }

        Optional<WorldPoint> anchor = snapshot.getNavigationTarget()
            .map(target -> new WorldPoint(target.getWorldX(), target.getWorldY(), target.getPlane()));
        Optional<TargetArea> area = targetArea(worldView, snapshot, anchor);
        Optional<NPC> npc = area.flatMap(targetArea -> findNpc(snapshot, targetArea));
        if (npc.isPresent()) {
            setNpc(npc.get());
            return;
        }

        area.flatMap(targetArea -> findObjectPoint(snapshot, targetArea))
            .or(() -> anchor)
            .filter(point -> isInLoadedScene(worldView, point))
            .ifPresentOrElse(this::setPoint, this::clear);
    }

    private Optional<TargetArea> targetArea(
            WorldView worldView, AutopilotSnapshot snapshot, Optional<WorldPoint> anchor) {
        if (anchor.isPresent()) {
            int radius = snapshot.getActiveStep().map(StepDefinition::getRadius).orElse(0);
            return Optional.of(new TargetArea(worldView, anchor.get(), Math.max(radius, MIN_ANCHOR_RADIUS)));
        }

        return Optional.ofNullable(client.getLocalPlayer()).map(Player::getWorldLocation)
            .map(point -> new TargetArea(worldView, point, Integer.MAX_VALUE));
    }

    private static boolean isInLoadedScene(WorldView worldView, WorldPoint point) {
        return point != null
            && point.getPlane() == worldView.getPlane()
            && LocalPoint.fromWorld(worldView, point.getX(), point.getY()) != null;
    }

    private Optional<NPC> findNpc(AutopilotSnapshot snapshot, TargetArea area) {
        return targets.findNpcs(snapshot.getHighlightNpcIds()).stream()
            .filter(npc -> area.contains(npc.getWorldView(), npc.getWorldLocation()))
            .min(Comparator.comparing(NPC::getWorldLocation, area.pointOrder())
                .thenComparingInt(NPC::getId).thenComparingInt(NPC::getIndex));
    }

    private Optional<WorldPoint> findObjectPoint(AutopilotSnapshot snapshot, TargetArea area) {
        return targets.findObjects(snapshot.getHighlightObjectIds()).stream()
            .filter(object -> object.getPlane() == area.center.getPlane())
            .filter(object -> area.contains(object.getWorldView(), object.getWorldLocation()))
            .min(Comparator.comparing(TileObject::getWorldLocation, area.pointOrder())
                .thenComparingInt(TileObject::getId))
            .map(TileObject::getWorldLocation);
    }

    private static final class TargetArea {
        private final WorldView worldView;
        private final WorldPoint center;
        private final int radius;

        private TargetArea(WorldView worldView, WorldPoint center, int radius) {
            this.worldView = worldView;
            this.center = center;
            this.radius = radius;
        }

        private boolean contains(WorldView candidateWorld, WorldPoint point) {
            return candidateWorld == worldView && point != null
                && point.getPlane() == center.getPlane() && center.distanceTo(point) <= radius;
        }

        private Comparator<WorldPoint> pointOrder() {
            return Comparator.<WorldPoint>comparingInt(center::distanceTo)
                .thenComparingInt(WorldPoint::getX).thenComparingInt(WorldPoint::getY);
        }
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

        if (ownsCurrentArrow()) {
            client.clearHintArrow();
        }
        dropOwnership();
    }

    private boolean ownsCurrentArrow() {
        if (!client.hasHintArrow()) {
            return false;
        }

        // The native arrow exposes a target, not a writer; identical-target or dual-despawned replacements are indistinguishable.
        if (ownedNpc != null) {
            NPC current = client.getHintArrowNpc();
            return current == ownedNpc
                || (current == null
                    && client.getHintArrowType() == HintArrowType.NPC
                    && !targets.findNpcs(Set.of(ownedNpc.getId())).contains(ownedNpc));
        }
        return ownedPoint != null && ownedPoint.equals(client.getHintArrowPoint());
    }

    private void dropOwnership() {
        ownedNpc = null;
        ownedPoint = null;
    }
}
