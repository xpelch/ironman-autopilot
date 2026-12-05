package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.task;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.HintArrowType;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.jupiter.api.Test;

final class HintArrowControllerTest {
    private static final WorldPoint DESTINATION = new WorldPoint(3200, 3200, 0);
    private static final WorldPoint OBJECT_POINT = new WorldPoint(3201, 3200, 0);
    private final OverlaySessionFixture fixture = new OverlaySessionFixture(task("travel").steps(List.of(
        StepDefinition.builder(StepType.TALK_TO_NPC, "Find the target")
            .worldPoint(new WorldLocation(3200, 3200, 0))
            .npcIds(List.of(NpcID.HANS)).objectIds(List.of(ObjectID.WELL)).build())).build());
    private final Client client = mock(Client.class);
    private final WorldView world = mock(WorldView.class);
    private final SceneTargetTracker tracker = new SceneTargetTracker(fixture.catalog);
    private final HintArrowController controller = new HintArrowController(client, tracker);

    HintArrowControllerTest() {
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getTopLevelWorldView()).thenReturn(world);
        fixture.publishInitialSnapshot();
    }

    @Test
    void sync_matchingNpcAndObject_prefersNpcOnCurrentPlane() {
        NPC samePlane = npc(world, 0);
        tracker.onNpcSpawned(npc(world, 1));
        tracker.onNpcSpawned(npc(mock(WorldView.class), 0));
        tracker.onNpcSpawned(samePlane);
        tracker.onTileObjectSpawned(object(world, 0));

        sync();

        verify(client).setHintArrow(samePlane);
        verify(client, never()).setHintArrow(OBJECT_POINT);
        verify(client, never()).setHintArrow(DESTINATION);
    }

    @Test
    void sync_onlyOffPlaneNpc_prefersObjectOnAnchorPlane() {
        NPC offPlane = npc(world, 1);
        tracker.onNpcSpawned(offPlane);
        tracker.onTileObjectSpawned(object(world, 0));

        sync();

        verify(client).setHintArrow(OBJECT_POINT);
        verify(client, never()).setHintArrow(offPlane);
    }

    @Test
    void sync_noNpc_usesObjectOnCurrentPlane() {
        tracker.onTileObjectSpawned(object(world, 1));
        tracker.onTileObjectSpawned(object(mock(WorldView.class), 0));
        tracker.onTileObjectSpawned(object(world, 0));

        sync();

        verify(client).setHintArrow(OBJECT_POINT);
    }

    @Test
    void sync_noEligibleEntity_usesDestinationWithoutResettingMatchingArrow() {
        tracker.onTileObjectSpawned(object(world, 1));
        sync();
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);

        sync();

        verify(client, times(1)).setHintArrow(DESTINATION);
    }

    @Test
    void sync_wrongWorldNpc_fallsBackToDestination() {
        NPC foreignNpc = npc(mock(WorldView.class), 0);
        tracker.onNpcSpawned(foreignNpc);

        sync();

        verify(client).setHintArrow(DESTINATION);
        verify(client, never()).setHintArrow(foreignNpc);
    }

    @Test
    void sync_wrongWorldObject_fallsBackToDestination() {
        tracker.onTileObjectSpawned(object(mock(WorldView.class), 0));

        sync();

        verify(client).setHintArrow(DESTINATION);
        verify(client, never()).setHintArrow(OBJECT_POINT);
    }

    @Test
    void sync_farMatchingEntities_fallsBackToDestination() {
        NPC farNpc = npc(world, 0);
        GameObject farObject = object(world, 0);
        when(farNpc.getWorldLocation()).thenReturn(new WorldPoint(3225, 3200, 0));
        when(farObject.getWorldLocation()).thenReturn(new WorldPoint(3200, 3225, 0));
        tracker.onNpcSpawned(farNpc);
        tracker.onTileObjectSpawned(farObject);

        sync();

        verify(client).setHintArrow(DESTINATION);
    }

    @Test
    void sync_sameDistanceNpc_prefersLowestWorldCoordinates() {
        NPC east = npc(world, 0);
        NPC west = npc(world, 0);
        when(west.getWorldLocation()).thenReturn(new WorldPoint(3198, 3200, 0));
        tracker.onNpcSpawned(east);
        tracker.onNpcSpawned(west);

        sync();

        verify(client).setHintArrow(west);
    }

    @Test
    void sync_multipleObjects_selectsNearestThenLowestCoordinates() {
        GameObject farther = object(world, 0);
        GameObject east = object(world, 0);
        GameObject west = object(world, 0);
        WorldPoint chosen = new WorldPoint(3199, 3200, 0);
        when(farther.getWorldLocation()).thenReturn(new WorldPoint(3198, 3200, 0));
        when(west.getWorldLocation()).thenReturn(chosen);
        tracker.onTileObjectSpawned(farther);
        tracker.onTileObjectSpawned(east);
        tracker.onTileObjectSpawned(west);

        sync();

        verify(client).setHintArrow(chosen);
    }

    @Test
    void sync_unanchoredStepOnUpperPlane_selectsNearestSamePlaneNpc() {
        OverlaySessionFixture unanchored = new OverlaySessionFixture(task("talk").steps(List.of(
            StepDefinition.builder(StepType.TALK_TO_NPC, "Find Hans")
                .npcIds(List.of(NpcID.HANS)).build())).build());
        unanchored.publishInitialSnapshot();
        SceneTargetTracker localTargets = new SceneTargetTracker(unanchored.catalog);
        HintArrowController localController = new HintArrowController(client, localTargets);
        Player player = mock(Player.class);
        when(client.getLocalPlayer()).thenReturn(player);
        when(world.getPlane()).thenReturn(1);
        when(player.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 1));
        NPC offPlane = npc(world, 0);
        NPC farther = npc(world, 1);
        NPC nearer = npc(world, 1);
        when(offPlane.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
        when(farther.getWorldLocation()).thenReturn(new WorldPoint(3203, 3200, 1));
        localTargets.onNpcSpawned(offPlane);
        localTargets.onNpcSpawned(farther);
        localTargets.onNpcSpawned(nearer);

        localController.sync(unanchored.session.getViewSnapshot(), true);

        verify(client).setHintArrow(nearer);
    }

    @Test
    void sync_foreignArrow_yieldsUntilItIsCleared() {
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(OBJECT_POINT);

        sync();
        verify(client, never()).setHintArrow(DESTINATION);
        when(client.hasHintArrow()).thenReturn(false);
        sync();

        verify(client).setHintArrow(DESTINATION);
    }

    @Test
    void clear_ownedNpcNoLongerResolves_clearsDanglingIndex() {
        tracker.onNpcSpawned(npc(world, 0));
        sync();
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowType()).thenReturn(HintArrowType.NPC);

        controller.clear();

        verify(client).clearHintArrow();
    }

    @Test
    void clear_ownedPoint_clearsOnce() {
        sync();
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);

        controller.clear();
        controller.clear();

        verify(client, times(1)).clearHintArrow();
    }

    @Test
    void clear_foreignReplacement_preservesItAndDropsOwnership() {
        sync();
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(OBJECT_POINT);
        controller.clear();
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);

        controller.clear();

        verify(client, never()).clearHintArrow();
    }

    @Test
    void sync_alreadyMatchingForeignArrow_doesNotClaimOwnership() {
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);

        sync();
        controller.clear();

        verify(client, never()).setHintArrow(DESTINATION);
        verify(client, never()).clearHintArrow();
    }

    @Test
    void clear_ownedNpc_clearsOnlyExactNpc() {
        NPC target = npc(world, 0);
        tracker.onNpcSpawned(target);
        sync();
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowNpc()).thenReturn(target);

        controller.clear();

        verify(client).clearHintArrow();
    }

    @Test
    void clear_differentNpcWithMatchingId_preservesForeignArrow() {
        tracker.onNpcSpawned(npc(world, 0));
        sync();
        NPC foreignNpc = npc(world, 0);
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowNpc()).thenReturn(foreignNpc);

        controller.clear();

        verify(client, never()).clearHintArrow();
    }

    private void sync() {
        controller.sync(fixture.session.getViewSnapshot(), true);
    }

    private static NPC npc(WorldView world, int plane) {
        NPC npc = mock(NPC.class);
        when(npc.getId()).thenReturn(NpcID.HANS);
        when(npc.getWorldView()).thenReturn(world);
        when(npc.getWorldLocation()).thenReturn(new WorldPoint(3202, 3200, plane));
        return npc;
    }

    private static GameObject object(WorldView world, int plane) {
        GameObject object = mock(GameObject.class);
        when(object.getId()).thenReturn(ObjectID.WELL);
        when(object.getWorldView()).thenReturn(world);
        when(object.getPlane()).thenReturn(plane);
        when(object.getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, plane));
        return object;
    }
}
