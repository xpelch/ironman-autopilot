package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.Shape;
import java.util.List;
import java.util.stream.Stream;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.Scene;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

final class WorldStepOverlayTest {
    private static final int NPC_ID = NpcID.ARDY_TWOPINTS_DIARY;
    private static final int OBJECT_ID = ObjectID.DORGESH_BANK_BOOTH;
    private static final int BASE_X = 3200;
    private static final int BASE_Y = 3200;
    private static final int GROUND_PLANE = 0;
    private static final WorldLocation DESTINATION = new WorldLocation(BASE_X + 3, BASE_Y + 4, GROUND_PLANE);

    private final WorldView world = projectionWorld();
    private final Client client = projectionClient(world);

    @ParameterizedTest
    @CsvSource({
        "true,  0, true,  true",
        "true,  1, true,  false",
        "false, 0, true,  false",
        "true,  0, false, false"
    })
    void render_npc_drawsOnlyCurrentWorldAndPlaneWithHull(
            boolean sameWorld, int plane, boolean hasHull, boolean drawsNpc) {
        StepDefinition step = StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to Two-pints")
            .npcIds(List.of(NPC_ID)).build();
        OverlaySessionFixture fixture = activeStep(step);
        SceneTargetTracker tracker = new SceneTargetTracker(fixture.catalog);
        Shape hull = new Rectangle(20, 30, 20, 40);
        tracker.onNpcSpawned(npc(sameWorld ? world : mock(WorldView.class), plane, hasHull ? hull : null));
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, tracker);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            List<Shape> expected = drawsNpc ? List.of(hull) : List.of();
            assertEquals(expected, graphics.outlines());
            assertEquals(expected, graphics.fills());
        }
    }

    @ParameterizedTest
    @CsvSource({"0, true, true", "1, true, false", "0, false, false"})
    void render_object_drawsOnlyCurrentPlaneWithClickbox(int plane, boolean hasClickbox, boolean drawsObject) {
        StepDefinition step = StepDefinition.builder(StepType.INTERACT_OBJECT, "Use the bank booth")
            .objectIds(List.of(OBJECT_ID)).build();
        OverlaySessionFixture fixture = activeStep(step);
        SceneTargetTracker tracker = new SceneTargetTracker(fixture.catalog);
        Shape clickbox = new Rectangle(50, 60, 35, 20);
        tracker.onTileObjectSpawned(object(world, plane, hasClickbox ? clickbox : null));
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, tracker);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            List<Shape> expected = drawsObject ? List.of(clickbox) : List.of();
            assertEquals(expected, graphics.outlines());
            assertEquals(expected, graphics.fills());
        }
    }

    @Test
    void render_visibleNavigationTarget_drawsProjectedTile() {
        OverlaySessionFixture fixture = activeStep(goTo(DESTINATION));
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, new SceneTargetTracker(fixture.catalog));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertEquals(1, graphics.outlines().size());
            Polygon polygon = assertInstanceOf(Polygon.class, graphics.outlines().get(0));
            assertEquals(4, polygon.npoints);
            assertTrue(polygon.getBounds().width > 0 && polygon.getBounds().height > 0);
            assertEquals(List.of(polygon), graphics.fills());
        }
    }

    @ParameterizedTest
    @MethodSource("unloadedDestinations")
    void render_navigationTargetOnAnotherPlaneOrOutsideLoadedScene_drawsNothing(WorldLocation target) {
        OverlaySessionFixture fixture = activeStep(goTo(target));
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, new SceneTargetTracker(fixture.catalog));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertTrue(graphics.outlines().isEmpty());
            assertTrue(graphics.fills().isEmpty());
        }
    }

    private static Stream<WorldLocation> unloadedDestinations() {
        return Stream.of(
            new WorldLocation(DESTINATION.getWorldX(), DESTINATION.getWorldY(), GROUND_PLANE + 1),
            new WorldLocation(BASE_X + Constants.SCENE_SIZE, DESTINATION.getWorldY(), GROUND_PLANE));
    }

    @Test
    void render_withoutSnapshot_drawsNothing() {
        OverlaySessionFixture fixture = new OverlaySessionFixture(task("travel").steps(List.of(goTo(DESTINATION))).build());
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, new SceneTargetTracker(fixture.catalog));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertTrue(graphics.outlines().isEmpty());
            assertTrue(graphics.fills().isEmpty());
        }
    }

    private static OverlaySessionFixture activeStep(StepDefinition step) {
        OverlaySessionFixture fixture = new OverlaySessionFixture(task("active").steps(List.of(step)).build());
        fixture.publishInitialSnapshot();
        return fixture;
    }

    private static StepDefinition goTo(WorldLocation destination) {
        return StepDefinition.builder(StepType.GO_TO, "Go to the destination").worldPoint(destination).build();
    }

    private static NPC npc(WorldView world, int plane, Shape hull) {
        NPC npc = mock(NPC.class);
        when(npc.getId()).thenReturn(NPC_ID);
        when(npc.getWorldView()).thenReturn(world);
        when(npc.getWorldLocation()).thenReturn(new WorldPoint(BASE_X, BASE_Y, plane));
        when(npc.getConvexHull()).thenReturn(hull);
        return npc;
    }

    private static TileObject object(WorldView world, int plane, Shape clickbox) {
        GameObject object = mock(GameObject.class);
        when(object.getId()).thenReturn(OBJECT_ID);
        when(object.getWorldView()).thenReturn(world);
        when(object.getPlane()).thenReturn(plane);
        when(object.getClickbox()).thenReturn(clickbox);
        return object;
    }

    private static WorldView projectionWorld() {
        Scene scene = mock(Scene.class);
        when(scene.getExtendedTileSettings())
            .thenReturn(new byte[4][Constants.EXTENDED_SCENE_SIZE][Constants.EXTENDED_SCENE_SIZE]);

        WorldView world = mock(WorldView.class);
        when(world.getId()).thenReturn(WorldView.TOPLEVEL);
        when(world.getPlane()).thenReturn(GROUND_PLANE);
        when(world.isTopLevel()).thenReturn(true);
        when(world.getBaseX()).thenReturn(BASE_X);
        when(world.getBaseY()).thenReturn(BASE_Y);
        when(world.getSizeX()).thenReturn(Constants.SCENE_SIZE);
        when(world.getSizeY()).thenReturn(Constants.SCENE_SIZE);
        when(world.getScene()).thenReturn(scene);
        return world;
    }

    private static Client projectionClient(WorldView world) {
        Client client = mock(Client.class);
        when(client.getTopLevelWorldView()).thenReturn(world);
        when(client.getWorldView(WorldView.TOPLEVEL)).thenReturn(world);
        when(client.getCameraX()).thenReturn(320);
        when(client.getCameraZ()).thenReturn(-128);
        when(client.getScale()).thenReturn(256);
        when(client.getViewportWidth()).thenReturn(320);
        when(client.getViewportHeight()).thenReturn(240);
        return client;
    }
}
