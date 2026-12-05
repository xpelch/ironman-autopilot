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
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameObject;
import net.runelite.api.GameState;
import net.runelite.api.HintArrowType;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.jupiter.api.Test;

final class HintArrowControllerTest {
    private static final int SCENE_BASE_X = 3150;
    private static final int SCENE_BASE_Y = 3150;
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
        when(world.getBaseX()).thenReturn(SCENE_BASE_X);
        when(world.getBaseY()).thenReturn(SCENE_BASE_Y);
        when(world.getSizeX()).thenReturn(Constants.SCENE_SIZE);
        when(world.getSizeY()).thenReturn(Constants.SCENE_SIZE);
        when(world.getPlane()).thenReturn(0);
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
    void sync_anchorBoundary_includesDistance24AndExcludesDistance25() {
        NPC onBoundary = npc(world, 0);
        when(onBoundary.getWorldLocation()).thenReturn(new WorldPoint(3224, 3200, 0));
        tracker.onNpcSpawned(onBoundary);

        sync();
        verify(client).setHintArrow(onBoundary);

        tracker.onNpcDespawned(onBoundary);
        NPC outside = npc(world, 0);
        when(outside.getWorldLocation()).thenReturn(new WorldPoint(3225, 3200, 0));
        tracker.onNpcSpawned(outside);
        when(client.hasHintArrow()).thenReturn(false);

        sync();
        verify(client).setHintArrow(DESTINATION);
    }

    @Test
    void sync_customStepRadiusAboveMinimum_honorsConfiguredBoundary() {
        OverlaySessionFixture wide = new OverlaySessionFixture(task("wide").steps(List.of(
            StepDefinition.builder(StepType.TALK_TO_NPC, "Find target")
                .worldPoint(new WorldLocation(3200, 3200, 0)).radius(30)
                .npcIds(List.of(NpcID.HANS)).build())).build());
        wide.publishInitialSnapshot();
        SceneTargetTracker localTargets = new SceneTargetTracker(wide.catalog);
        HintArrowController localController = new HintArrowController(client, localTargets);
        NPC onCustomBoundary = npc(world, 0);
        when(onCustomBoundary.getWorldLocation()).thenReturn(new WorldPoint(3230, 3200, 0));
        localTargets.onNpcSpawned(onCustomBoundary);

        localController.sync(wide.session.getViewSnapshot(), true);
        verify(client).setHintArrow(onCustomBoundary);

        localTargets.onNpcDespawned(onCustomBoundary);
        NPC beyondCustomBoundary = npc(world, 0);
        when(beyondCustomBoundary.getWorldLocation()).thenReturn(new WorldPoint(3231, 3200, 0));
        localTargets.onNpcSpawned(beyondCustomBoundary);
        when(client.hasHintArrow()).thenReturn(false);

        localController.sync(wide.session.getViewSnapshot(), true);
        verify(client).setHintArrow(DESTINATION);
    }

    @Test
    void sync_adversarialEncounterOrder_picksLowestCoordinatesIdAndIndex() {
        NPC first = npc(world, 0);
        NPC second = npc(world, 0);
        tracker.onNpcSpawned(first);
        tracker.onNpcSpawned(second);
        List<NPC> encountered = new ArrayList<>(tracker.findNpcs(Set.of(NpcID.HANS)));
        NPC encounteredFirst = encountered.get(0);
        NPC encounteredSecond = encountered.get(1);
        when(encounteredFirst.getWorldLocation()).thenReturn(new WorldPoint(3202, 3200, 0));
        when(encounteredSecond.getWorldLocation()).thenReturn(new WorldPoint(3198, 3200, 0));

        sync();
        verify(client).setHintArrow(encounteredSecond);

        when(client.hasHintArrow()).thenReturn(false);
        when(encounteredFirst.getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, 0));
        when(encounteredSecond.getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, 0));
        when(encounteredFirst.getIndex()).thenReturn(20);
        when(encounteredSecond.getIndex()).thenReturn(5);

        sync();
        verify(client, times(2)).setHintArrow(encounteredSecond);
    }

    @Test
    void sync_sameLocationDifferentNpcIds_prefersLowestIdAdversarially() {
        OverlaySessionFixture multiId = new OverlaySessionFixture(task("multi").steps(List.of(
            StepDefinition.builder(StepType.TALK_TO_NPC, "Find NPC")
                .worldPoint(new WorldLocation(3200, 3200, 0))
                .npcIds(List.of(NpcID.HANS, NpcID.ARDY_TWOPINTS_DIARY)).build())).build());
        multiId.publishInitialSnapshot();
        SceneTargetTracker localTargets = new SceneTargetTracker(multiId.catalog);
        HintArrowController localController = new HintArrowController(client, localTargets);
        NPC higherId = npc(world, 0);
        NPC lowerId = npc(world, 0);
        int low = Math.min(NpcID.HANS, NpcID.ARDY_TWOPINTS_DIARY);
        int high = Math.max(NpcID.HANS, NpcID.ARDY_TWOPINTS_DIARY);
        when(higherId.getId()).thenReturn(high);
        when(lowerId.getId()).thenReturn(low);
        localTargets.onNpcSpawned(higherId);
        localTargets.onNpcSpawned(lowerId);

        localController.sync(multiId.session.getViewSnapshot(), true);

        verify(client).setHintArrow(lowerId);
    }

    @Test
    void sync_multipleObjects_selectsNearestThenLowestCoordinates() {
        GameObject first = object(world, 0);
        GameObject second = object(world, 0);
        tracker.onTileObjectSpawned(first);
        tracker.onTileObjectSpawned(second);
        List<GameObject> encountered = new ArrayList<>();
        tracker.findObjects(Set.of(ObjectID.WELL)).forEach(item -> encountered.add((GameObject) item));
        WorldPoint chosen = new WorldPoint(3199, 3200, 0);
        when(encountered.get(0).getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, 0));
        when(encountered.get(1).getWorldLocation()).thenReturn(chosen);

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
        NPC first = npc(world, 1);
        NPC second = npc(world, 1);
        localTargets.onNpcSpawned(first);
        localTargets.onNpcSpawned(second);
        List<NPC> encountered = new ArrayList<>(localTargets.findNpcs(Set.of(NpcID.HANS)));
        when(encountered.get(0).getWorldLocation()).thenReturn(new WorldPoint(3205, 3200, 1));
        when(encountered.get(1).getWorldLocation()).thenReturn(new WorldPoint(3201, 3200, 1));
        NPC offPlane = npc(world, 0);
        when(offPlane.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
        localTargets.onNpcSpawned(offPlane);

        localController.sync(unanchored.session.getViewSnapshot(), true);

        verify(client).setHintArrow(encountered.get(1));
    }

    @Test
    void sync_activeOwnedArrowReplacedByForeignArrow_dropsOwnershipAndPreservesForeignArrow() {
        sync();
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(OBJECT_POINT);

        sync();
        verify(client, never()).setHintArrow(OBJECT_POINT);

        when(client.getHintArrowPoint()).thenReturn(DESTINATION);
        controller.clear();

        verify(client, never()).clearHintArrow();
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
    void clear_ownedNpcDespawnedAndUnresolved_clearsDanglingIndex() {
        NPC target = npc(world, 0);
        tracker.onNpcSpawned(target);
        sync();
        tracker.onNpcDespawned(target);
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowType()).thenReturn(HintArrowType.NPC);

        controller.clear();

        verify(client).clearHintArrow();
    }

    @Test
    void clear_foreignNpcUnresolvedWhileOwnedNpcRemainsLive_preservesForeignArrow() {
        NPC owned = npc(world, 0);
        tracker.onNpcSpawned(owned);
        sync();
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowType()).thenReturn(HintArrowType.NPC);
        when(client.getHintArrowNpc()).thenReturn(null);

        controller.clear();

        verify(client, never()).clearHintArrow();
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

    @Test
    void sync_destinationOutsideLoadedScene_clearsOwnedArrowWithoutSettingOffScenePoint() {
        sync();
        verify(client).setHintArrow(DESTINATION);
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);

        WorldLocation offSceneTarget = new WorldLocation(SCENE_BASE_X + Constants.SCENE_SIZE + 50, SCENE_BASE_Y + 50, 0);
        OverlaySessionFixture offScene = new OverlaySessionFixture(task("far").steps(List.of(
            StepDefinition.builder(StepType.GO_TO, "Travel far away")
                .worldPoint(offSceneTarget).build())).build());
        offScene.publishInitialSnapshot();

        controller.sync(offScene.session.getViewSnapshot(), true);

        verify(client).clearHintArrow();
        verify(client, never()).setHintArrow(new WorldPoint(offSceneTarget.getWorldX(), offSceneTarget.getWorldY(), 0));
    }

    @Test
    void sync_destinationOnDifferentPlane_clearsOwnedArrow() {
        sync();
        verify(client).setHintArrow(DESTINATION);
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);
        when(world.getPlane()).thenReturn(1);

        sync();

        verify(client).clearHintArrow();
        verify(client, times(1)).setHintArrow(DESTINATION);
    }

    @Test
    void sync_destinationOutsideLoadedScene_preservesForeignArrow() {
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(OBJECT_POINT);
        OverlaySessionFixture offScene = new OverlaySessionFixture(task("far").steps(List.of(
            StepDefinition.builder(StepType.GO_TO, "Travel far away")
                .worldPoint(new WorldLocation(SCENE_BASE_X + Constants.SCENE_SIZE + 40, SCENE_BASE_Y, 0)).build())).build());
        offScene.publishInitialSnapshot();

        controller.sync(offScene.session.getViewSnapshot(), true);

        verify(client, never()).clearHintArrow();
        verify(client, never()).setHintArrow(DESTINATION);
    }

    @Test
    void sync_guidanceYieldedToQuestHelper_clearsOwnedArrowAndPreservesForeignArrow() {
        sync();
        verify(client).setHintArrow(DESTINATION);
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);

        OverlaySessionFixture yielded = new OverlaySessionFixture(task("quest").steps(List.of(
            StepDefinition.builder(StepType.DO_QUEST, "Follow Quest Helper")
                .quest(Quest.WATERFALL_QUEST).build())).build());
        yielded.publishInitialSnapshot();

        controller.sync(yielded.session.getViewSnapshot(), true);

        verify(client).clearHintArrow();

        when(client.getHintArrowPoint()).thenReturn(OBJECT_POINT);
        controller.sync(yielded.session.getViewSnapshot(), true);
        verify(client, times(1)).clearHintArrow();
    }

    @Test
    void sync_offPlaneNpcMatchingAnchorPlane_clearsOwnedArrowInsteadOfSettingNpc() {
        sync();
        verify(client).setHintArrow(DESTINATION);
        when(client.hasHintArrow()).thenReturn(true);
        when(client.getHintArrowPoint()).thenReturn(DESTINATION);

        OverlaySessionFixture upperFloorFixture = new OverlaySessionFixture(task("upper-floor").steps(List.of(
            StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to upstairs NPC")
                .worldPoint(new WorldLocation(3200, 3200, 1))
                .npcIds(List.of(NpcID.HANS))
                .build())).build());
        upperFloorFixture.publishInitialSnapshot();
        NPC upstairsNpc = npc(world, 1);
        tracker.onNpcSpawned(upstairsNpc);

        controller.sync(upperFloorFixture.session.getViewSnapshot(), true);

        verify(client).clearHintArrow();
        verify(client, never()).setHintArrow(upstairsNpc);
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
