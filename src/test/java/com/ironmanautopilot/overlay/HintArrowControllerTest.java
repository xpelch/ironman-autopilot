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
import net.runelite.api.NPC;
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
    void sync_onlyOffPlaneNpc_prefersNpcOverObject() {
        NPC offPlane = npc(world, 1);
        tracker.onNpcSpawned(offPlane);
        tracker.onTileObjectSpawned(object(world, 0));

        sync();

        verify(client).setHintArrow(offPlane);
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
