package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.overlay.navigation.ScenePathfinder;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Color;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.Constants;
import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Quest;
import net.runelite.api.Scene;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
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
    void render_visibleNavigationTarget_drawsProjectedTileChevronAndActionLabel() {
        OverlaySessionFixture fixture = activeStep(goTo(DESTINATION));
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, new SceneTargetTracker(fixture.catalog));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            List<Polygon> polygons = graphics.outlines().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .collect(Collectors.toList());
            assertEquals(2, polygons.size());
            assertEquals(2, graphics.fills().size());
            Polygon tilePolygon = polygons.get(0);
            Polygon chevronPolygon = polygons.get(1);
            assertEquals(4, tilePolygon.npoints);
            assertTrue(tilePolygon.getBounds().width > 0 && tilePolygon.getBounds().height > 0);
            assertEquals(6, chevronPolygon.npoints);
            assertTrue(graphics.text().contains("Go here"));
        }
    }

    @Test
    void render_primaryNpcWithProjectionData_drawsFloatingActionLabelAndBouncingChevron() {
        StepDefinition step = StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to Two-pints")
            .npcIds(List.of(NPC_ID))
            .action("Claim")
            .build();
        OverlaySessionFixture fixture = activeStep(step);
        SceneTargetTracker tracker = new SceneTargetTracker(fixture.catalog);
        NPC targetNpc = npc(world, GROUND_PLANE, new Rectangle(20, 30, 20, 40));
        LocalPoint npcLocal = LocalPoint.fromWorld(world, BASE_X + 3, BASE_Y + 4);
        when(targetNpc.getLocalLocation()).thenReturn(npcLocal);
        when(targetNpc.getLogicalHeight()).thenReturn(160);
        when(targetNpc.getCanvasTextLocation(any(), eq("Claim"), eq(200))).thenReturn(new Point(120, 90));
        tracker.onNpcSpawned(targetNpc);
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, tracker);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertTrue(graphics.text().contains("Claim"));
            assertTrue(graphics.outlines().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .anyMatch(polygon -> polygon.npoints == 6));
            assertTrue(graphics.fills().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .anyMatch(polygon -> polygon.npoints == 6));
        }
    }

    @Test
    void render_primaryObjectWithProjectionData_drawsFloatingActionLabelAndBouncingChevron() {
        StepDefinition step = StepDefinition.builder(StepType.INTERACT_OBJECT, "Use bank booth")
            .objectIds(List.of(OBJECT_ID))
            .action("Bank")
            .build();
        OverlaySessionFixture fixture = activeStep(step);
        SceneTargetTracker tracker = new SceneTargetTracker(fixture.catalog);
        TileObject targetObject = object(world, GROUND_PLANE, new Rectangle(50, 60, 35, 20));
        LocalPoint objectLocal = LocalPoint.fromWorld(world, BASE_X + 3, BASE_Y + 4);
        when(targetObject.getLocalLocation()).thenReturn(objectLocal);
        when(targetObject.getCanvasTextLocation(any(), eq("Bank"), eq(120))).thenReturn(new Point(140, 100));
        tracker.onTileObjectSpawned(targetObject);
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, tracker);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertTrue(graphics.text().contains("Bank"));
            assertTrue(graphics.outlines().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .anyMatch(polygon -> polygon.npoints == 6));
            assertTrue(graphics.fills().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .anyMatch(polygon -> polygon.npoints == 6));
        }
    }

    @Test
    void render_withModelOutlineRenderer_drawsSilhouettesInsteadOfHullAndClickbox() {
        StepDefinition step = StepDefinition.builder(StepType.TALK_TO_NPC, "Talk or interact")
            .npcIds(List.of(NPC_ID))
            .objectIds(List.of(OBJECT_ID))
            .build();
        OverlaySessionFixture fixture = activeStep(step);
        SceneTargetTracker tracker = new SceneTargetTracker(fixture.catalog);
        NPC targetNpc = npc(world, GROUND_PLANE, new Rectangle(10, 10, 20, 20));
        TileObject targetObject = object(world, GROUND_PLANE, new Rectangle(30, 30, 20, 20));
        tracker.onNpcSpawned(targetNpc);
        tracker.onTileObjectSpawned(targetObject);
        ModelOutlineRenderer outlineRenderer = mock(ModelOutlineRenderer.class);
        WorldStepOverlay overlay = new WorldStepOverlay(
            client, configWithBuiltInPath(true), fixture.session, tracker, outlineRenderer, null);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            verify(outlineRenderer).drawOutline(eq(targetNpc), eq(3), any(Color.class), eq(2));
            verify(outlineRenderer).drawOutline(eq(targetObject), eq(3), any(Color.class), eq(2));
            assertTrue(graphics.outlines().isEmpty());
        }
    }

    @Test
    void render_withPathfinderAndBuiltInPathToggle_drawsFloorPathOnlyWhenEnabled() {
        OverlaySessionFixture fixture = activeStep(goTo(DESTINATION));
        Player player = mock(Player.class);
        when(player.getWorldLocation()).thenReturn(new WorldPoint(BASE_X + 1, BASE_Y + 4, GROUND_PLANE));
        when(client.getLocalPlayer()).thenReturn(player);

        WorldStepOverlay enabledOverlay = new WorldStepOverlay(
            client,
            configWithBuiltInPath(true),
            fixture.session,
            new SceneTargetTracker(fixture.catalog),
            null,
            new ScenePathfinder());
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            enabledOverlay.render(graphics.graphics());

            long floorPathDraws = graphics.outlines().stream().filter(Path2D.class::isInstance).count();
            assertEquals(2, floorPathDraws);
        }

        WorldStepOverlay disabledOverlay = new WorldStepOverlay(
            client,
            configWithBuiltInPath(false),
            fixture.session,
            new SceneTargetTracker(fixture.catalog),
            null,
            new ScenePathfinder());
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            disabledOverlay.render(graphics.graphics());

            long floorPathDraws = graphics.outlines().stream().filter(Path2D.class::isInstance).count();
            assertEquals(0, floorPathDraws);
        }
    }

    @Test
    void render_stepWithCustomAction_drawsCustomFloatingActionLabel() {
        StepDefinition step = StepDefinition.builder(StepType.INTERACT_OBJECT, "Steal silk")
            .worldPoint(DESTINATION)
            .objectIds(List.of(OBJECT_ID))
            .action("Steal-from")
            .build();
        OverlaySessionFixture fixture = activeStep(step);
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, new SceneTargetTracker(fixture.catalog));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertTrue(graphics.text().contains("Steal-from"));
            assertFalse(graphics.text().contains("Interact"));
        }
    }

    @Test
    void render_bouncingChevron_oscillatesVerticallyWithGameCycle() {
        OverlaySessionFixture fixture = activeStep(goTo(DESTINATION));
        WorldStepOverlay overlay = new WorldStepOverlay(client, fixture.session, new SceneTargetTracker(fixture.catalog));

        when(client.getGameCycle()).thenReturn(0);
        int initialTipY;
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            Polygon chevron = assertInstanceOf(Polygon.class, graphics.outlines().get(1));
            initialTipY = chevron.ypoints[0];
        }

        when(client.getGameCycle()).thenReturn(11);
        int bouncedTipY;
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            Polygon chevron = assertInstanceOf(Polygon.class, graphics.outlines().get(1));
            bouncedTipY = chevron.ypoints[0];
        }

        assertNotEquals(initialTipY, bouncedTipY);
    }

    @Test
    void render_yieldedToQuestHelperOrPaused_suppressesAllRendering() {
        StepDefinition questStep = StepDefinition.builder(StepType.DO_QUEST, "Continue quest in Quest Helper")
            .quest(Quest.WATERFALL_QUEST)
            .build();
        OverlaySessionFixture questFixture = activeStep(questStep);
        assertTrue(questFixture.session.getLatestSnapshot().orElseThrow().isGuidanceYieldedToQuestHelper());
        ModelOutlineRenderer outlineRenderer = mock(ModelOutlineRenderer.class);
        WorldStepOverlay questOverlay = new WorldStepOverlay(
            client,
            configWithBuiltInPath(true),
            questFixture.session,
            new SceneTargetTracker(questFixture.catalog),
            outlineRenderer,
            new ScenePathfinder());

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            questOverlay.render(graphics.graphics());

            assertTrue(graphics.outlines().isEmpty());
            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.text().isEmpty());
            verifyNoInteractions(outlineRenderer);
        }

        OverlaySessionFixture pausedFixture = activeStep(goTo(DESTINATION));
        pausedFixture.session.setGuidancePaused(true);
        WorldStepOverlay pausedOverlay = new WorldStepOverlay(
            client, pausedFixture.session, new SceneTargetTracker(pausedFixture.catalog));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            pausedOverlay.render(graphics.graphics());

            assertTrue(graphics.outlines().isEmpty());
            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.text().isEmpty());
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
            assertTrue(graphics.text().isEmpty());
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
            assertTrue(graphics.text().isEmpty());
        }
    }

    private static IronmanAutopilotConfig configWithBuiltInPath(boolean builtInPath) {
        return new IronmanAutopilotConfig() {
            @Override
            public boolean showBuiltInPath() {
                return builtInPath;
            }
        };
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

        CollisionData[] collisionMaps = new CollisionData[4];
        int[][] openFlags = new int[Constants.SCENE_SIZE][Constants.SCENE_SIZE];
        collisionMaps[GROUND_PLANE] = () -> openFlags;

        WorldView world = mock(WorldView.class);
        when(world.getId()).thenReturn(WorldView.TOPLEVEL);
        when(world.getPlane()).thenReturn(GROUND_PLANE);
        when(world.isTopLevel()).thenReturn(true);
        when(world.getBaseX()).thenReturn(BASE_X);
        when(world.getBaseY()).thenReturn(BASE_Y);
        when(world.getSizeX()).thenReturn(Constants.SCENE_SIZE);
        when(world.getSizeY()).thenReturn(Constants.SCENE_SIZE);
        when(world.getTileSettings())
            .thenReturn(new byte[4][Constants.SCENE_SIZE][Constants.SCENE_SIZE]);
        when(world.getTileHeights())
            .thenReturn(new int[4][Constants.SCENE_SIZE + 1][Constants.SCENE_SIZE + 1]);
        when(world.getCollisionMaps()).thenReturn(collisionMaps);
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
