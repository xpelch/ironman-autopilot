package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.indexed;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.scene;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

final class SceneTargetTrackerTest {
    private static final int TRACKED_NPC = NpcID.ARDY_TWOPINTS_DIARY;
    private static final int TRANSFORMED_NPC = NpcID.MOLANISK;
    private static final int OTHER_NPC = NpcID.SLAYER_ABBERANT_SPECTRE_1;
    private static final int TRACKED_OBJECT = ObjectID.DORGESH_BANK_BOOTH;
    private static final int OTHER_OBJECT = ObjectID.CONTACT_BANK_BOOTH;
    private static final String TASK = "targets";

    private final SceneTargetTracker tracker = new SceneTargetTracker(GuideCatalog.of(
        List.of(task(TASK).steps(List.of(
            StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to NPCs")
                .npcIds(List.of(TRACKED_NPC, TRANSFORMED_NPC)).build(),
            StepDefinition.builder(StepType.INTERACT_OBJECT, "Use a bank booth")
                .objectIds(List.of(TRACKED_OBJECT)).build())).build()),
        List.of(route("route", TASK))));

    @Test
    void seed_worldViewWithMultiplePlanesAndBridgeTiles_indexesOnlyReferencedIds() {
        NPC trackedNpc = npc(TRACKED_NPC, 4);
        NPC otherNpc = npc(OTHER_NPC, 7);
        GameObject groundBooth = object(TRACKED_OBJECT);
        GameObject upperBooth = object(TRACKED_OBJECT);
        GameObject bridgeBooth = object(TRACKED_OBJECT);
        Tile ground = tile(tile(null, bridgeBooth), groundBooth, object(OTHER_OBJECT), null);
        Tile upper = tile(null, upperBooth);
        Tile[][][] tiles = {{{ground, null}}, {{upper, null}}};
        WorldView world = world(Map.of(4, trackedNpc, 7, otherNpc), tiles);

        tracker.seed(world);

        assertEquals(List.of(trackedNpc), tracker.findNpcs(List.of(TRACKED_NPC, OTHER_NPC)));
        assertEquals(Set.of(groundBooth, upperBooth, bridgeBooth),
            Set.copyOf(tracker.findObjects(List.of(TRACKED_OBJECT, OTHER_OBJECT))));
    }

    @ParameterizedTest
    @ValueSource(ints = {TRANSFORMED_NPC, OTHER_NPC})
    void onNpcChanged_afterTransformation_removesOldBucketAndTracksOnlyReferencedNewId(int newNpcId) {
        NPC npc = npc(TRACKED_NPC, 4);
        tracker.onNpcSpawned(npc);
        when(npc.getId()).thenReturn(newNpcId);

        tracker.onNpcChanged(npc, TRACKED_NPC);

        assertEquals(List.of(), tracker.findNpcs(List.of(TRACKED_NPC)));
        List<NPC> expected = newNpcId == TRANSFORMED_NPC ? List.of(npc) : List.of();
        assertEquals(expected, tracker.findNpcs(List.of(newNpcId)));
    }

    @Test
    void onRegionLoaded_npcIndicesAreReused_restoresSurvivorWithoutRestoringStaleIdentities() {
        NPC survivor = npc(TRACKED_NPC, 4);
        NPC despawned = npc(TRACKED_NPC, 7);
        NPC movedOutOfScene = npc(TRACKED_NPC, 9);
        NPC replacement = npc(TRACKED_NPC, 9);
        tracker.onNpcSpawned(survivor);
        tracker.onNpcSpawned(despawned);
        tracker.onNpcSpawned(movedOutOfScene);
        tracker.onTileObjectSpawned(object(TRACKED_OBJECT));
        tracker.onRegionLoading();
        assertEquals(List.of(), tracker.findNpcs(List.of(TRACKED_NPC)));
        assertEquals(List.of(), tracker.findObjects(List.of(TRACKED_OBJECT)));
        tracker.onNpcDespawned(despawned);
        tracker.onNpcSpawned(replacement);

        tracker.onRegionLoaded(world(Map.of(4, survivor, 9, replacement), new Tile[0][][]));

        assertEquals(Set.of(survivor, replacement), Set.copyOf(tracker.findNpcs(List.of(TRACKED_NPC))));
    }

    private static WorldView world(Map<Integer, NPC> npcs, Tile[][][] tiles) {
        WorldView world = mock(WorldView.class);
        Scene scene = scene(tiles);
        doReturn(indexed(npcs)).when(world).npcs();
        when(world.getScene()).thenReturn(scene);
        return world;
    }

    private static Tile tile(Tile bridge, GameObject... objects) {
        Tile tile = mock(Tile.class);
        when(tile.getBridge()).thenReturn(bridge);
        when(tile.getGameObjects()).thenReturn(objects);
        return tile;
    }

    private static GameObject object(int objectId) {
        GameObject object = mock(GameObject.class);
        when(object.getId()).thenReturn(objectId);
        return object;
    }

    private static NPC npc(int npcId, int index) {
        NPC npc = mock(NPC.class);
        when(npc.getId()).thenReturn(npcId);
        when(npc.getIndex()).thenReturn(index);
        return npc;
    }
}
