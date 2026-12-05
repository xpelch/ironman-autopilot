package com.ironmanautopilot.overlay.navigation;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountStateTracker;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.BankCacheStore;
import com.ironmanautopilot.state.ClientStateReader;
import com.ironmanautopilot.state.InMemoryProfileStorage;
import com.ironmanautopilot.state.NavigationTargetSink;
import com.ironmanautopilot.state.TaskOverrideStore;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.CollisionData;
import net.runelite.api.Constants;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.worldmap.WorldMap;
import net.runelite.api.worldmap.WorldMapData;
import org.junit.jupiter.api.Test;

final class WorldMapLineOverlayTest {
    private static final int SURFACE_BOUNDARY = 6400;
    private static final Rectangle MAP_BOUNDS = new Rectangle(20, 20, 280, 200);
    private static final Point MAP_CENTER = new Point(3200, 3200);
    private static final WorldPoint SURFACE_PLAYER_POINT = new WorldPoint(3190, 3200, 0);
    private static final WorldLocation SURFACE_PLAYER_LOCATION = new WorldLocation(3190, 3200, 0);
    private static final WorldLocation SURFACE_TARGET = new WorldLocation(3220, 3210, 0);
    private static final WorldPoint UNDERGROUND_PLAYER_POINT = new WorldPoint(3734, 10271, 0);
    private static final WorldLocation UNDERGROUND_TARGET = new WorldLocation(3734, 10271, 0);

    @Test
    void render_openWorldMapOnSurfaceInScene_drawsWalkablePathPolylineAndDestinationRingAndRestoresGraphicsState() {
        SessionHarness harness = new SessionHarness(goToTask(SURFACE_TARGET))
            .playerLocation(SURFACE_PLAYER_LOCATION);
        harness.startAndSync();
        WorldMapData surfaceData = (worldX, worldY) -> worldX < SURFACE_BOUNDARY && worldY < SURFACE_BOUNDARY;
        Client client = fakeClient(
            fakeWorldView(3150, 3150, 0),
            fakePlayer(SURFACE_PLAYER_POINT),
            fakeMapWidget(MAP_BOUNDS, false),
            fakeWorldMap(MAP_CENTER, 4.0f, surfaceData));
        // Confirm world map route follows showWorldMapPin even when showMinimapGuidance is false.
        WorldMapLineOverlay overlay = new WorldMapLineOverlay(
            client, config(true, false), harness.session, new ScenePathfinder());

        try (RecordingGraphics recording = new RecordingGraphics()) {
            Graphics2D graphics = recording.graphics();
            Rectangle initialClip = new Rectangle(0, 0, 320, 240);
            Stroke initialStroke = new BasicStroke(3.0f);
            Color initialColor = Color.ORANGE;
            graphics.setClip(initialClip);
            graphics.setStroke(initialStroke);
            graphics.setColor(initialColor);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

            assertNull(overlay.render(graphics));

            long pathDraws = recording.outlines().stream().filter(Path2D.class::isInstance).count();
            long ringDraws = recording.outlines().stream().filter(Ellipse2D.class::isInstance).count();
            assertEquals(2, pathDraws);
            assertEquals(2, ringDraws);
            assertEquals(initialClip, graphics.getClipBounds());
            assertSame(initialStroke, graphics.getStroke());
            assertSame(initialColor, graphics.getColor());
            assertEquals(
                RenderingHints.VALUE_ANTIALIAS_OFF,
                graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING));
        }
    }

    @Test
    void render_offSceneTarget_drawsNoCrowFliesLine() {
        WorldLocation distantTarget = new WorldLocation(2830, 3340, 0);
        SessionHarness harness = new SessionHarness(goToTask(distantTarget))
            .playerLocation(SURFACE_PLAYER_LOCATION);
        harness.startAndSync();
        WorldMapData surfaceData = (worldX, worldY) -> true;
        Client client = fakeClient(
            fakeWorldView(3150, 3150, 0),
            fakePlayer(SURFACE_PLAYER_POINT),
            fakeMapWidget(MAP_BOUNDS, false),
            fakeWorldMap(MAP_CENTER, 4.0f, surfaceData));
        WorldMapLineOverlay overlay = new WorldMapLineOverlay(
            client, config(true, true), harness.session, new ScenePathfinder());

        try (RecordingGraphics recording = new RecordingGraphics()) {
            assertNull(overlay.render(recording.graphics()));
            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }
    }

    @Test
    void render_offSurfacePlayerTargetOrNullMapData_drawsNothing() {
        WorldMapData surfaceData = (worldX, worldY) -> worldX < SURFACE_BOUNDARY && worldY < SURFACE_BOUNDARY;
        Widget visibleMap = fakeMapWidget(MAP_BOUNDS, false);
        WorldView worldView = fakeWorldView(3150, 3150, 0);

        // Underground target (e.g., Fossil Island underwater seaweed y = 10271).
        SessionHarness undergroundTargetHarness = new SessionHarness(goToTask(UNDERGROUND_TARGET))
            .playerLocation(SURFACE_PLAYER_LOCATION);
        undergroundTargetHarness.startAndSync();
        Client undergroundTargetClient = fakeClient(
            worldView, fakePlayer(SURFACE_PLAYER_POINT), visibleMap, fakeWorldMap(MAP_CENTER, 4.0f, surfaceData));
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new WorldMapLineOverlay(undergroundTargetClient, config(true, true), undergroundTargetHarness.session)
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Underground player with surface target.
        SessionHarness surfaceTargetHarness = new SessionHarness(goToTask(SURFACE_TARGET))
            .playerLocation(UNDERGROUND_TARGET);
        surfaceTargetHarness.startAndSync();
        Client undergroundPlayerClient = fakeClient(
            worldView, fakePlayer(UNDERGROUND_PLAYER_POINT), visibleMap, fakeWorldMap(MAP_CENTER, 4.0f, surfaceData));
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new WorldMapLineOverlay(undergroundPlayerClient, config(true, true), surfaceTargetHarness.session)
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Null WorldMapData with on-surface player and target.
        SessionHarness validSurfaceHarness = new SessionHarness(goToTask(SURFACE_TARGET))
            .playerLocation(SURFACE_PLAYER_LOCATION);
        validSurfaceHarness.startAndSync();
        Client nullMapDataClient = fakeClient(
            worldView, fakePlayer(SURFACE_PLAYER_POINT), visibleMap, fakeWorldMap(MAP_CENTER, 4.0f, null));
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new WorldMapLineOverlay(nullMapDataClient, config(true, true), validSurfaceHarness.session)
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }
    }

    @Test
    void render_configDisabledHiddenWidgetPausedOrYielded_drawsNothing() {
        WorldMapData surfaceData = (worldX, worldY) -> true;
        WorldView worldView = fakeWorldView(3150, 3150, 0);
        Player player = fakePlayer(SURFACE_PLAYER_POINT);
        WorldMap worldMap = fakeWorldMap(MAP_CENTER, 4.0f, surfaceData);
        Client visibleMapClient = fakeClient(worldView, player, fakeMapWidget(MAP_BOUNDS, false), worldMap);

        SessionHarness activeHarness = new SessionHarness(goToTask(SURFACE_TARGET))
            .playerLocation(SURFACE_PLAYER_LOCATION);
        activeHarness.startAndSync();

        // showWorldMapPin = false suppresses overlay even when showMinimapGuidance = true.
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new WorldMapLineOverlay(visibleMapClient, config(false, true), activeHarness.session)
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Hidden world map widget.
        Client hiddenMapClient = fakeClient(worldView, player, fakeMapWidget(MAP_BOUNDS, true), worldMap);
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new WorldMapLineOverlay(hiddenMapClient, config(true, true), activeHarness.session)
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Paused session.
        activeHarness.session.setGuidancePaused(true);
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new WorldMapLineOverlay(visibleMapClient, config(true, true), activeHarness.session)
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Yielded to Quest Helper.
        TaskDefinition questTask = task("quest-yield")
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Finish quest")
                .quest(Quest.COOKS_ASSISTANT)
                .worldPoint(SURFACE_TARGET)
                .build()))
            .build();
        SessionHarness yieldedHarness = new SessionHarness(questTask)
            .questState(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS)
            .playerLocation(SURFACE_PLAYER_LOCATION);
        yieldedHarness.startAndSync();
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new WorldMapLineOverlay(visibleMapClient, config(true, true), yieldedHarness.session)
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }
    }

    private static TaskDefinition goToTask(WorldLocation target) {
        return task("world-map-task")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Travel to destination")
                .worldPoint(target)
                .build()))
            .build();
    }

    private static IronmanAutopilotConfig config(boolean showWorldMapPin, boolean showMinimapGuidance) {
        return new IronmanAutopilotConfig() {
            @Override
            public boolean showWorldMapPin() {
                return showWorldMapPin;
            }

            @Override
            public boolean showMinimapGuidance() {
                return showMinimapGuidance;
            }
        };
    }

    private static WorldView fakeWorldView(int baseX, int baseY, int plane) {
        int[][] emptyFlags = new int[Constants.SCENE_SIZE][Constants.SCENE_SIZE];
        CollisionData collisionData = (CollisionData) Proxy.newProxyInstance(
            CollisionData.class.getClassLoader(),
            new Class<?>[] {CollisionData.class},
            (proxy, method, args) -> "getFlags".equals(method.getName()) ? emptyFlags : defaultValue(method.getReturnType()));
        CollisionData[] maps = new CollisionData[] {collisionData, collisionData, collisionData, collisionData};
        return (WorldView) Proxy.newProxyInstance(
            WorldView.class.getClassLoader(),
            new Class<?>[] {WorldView.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getId":
                        return WorldView.TOPLEVEL;
                    case "isTopLevel":
                        return true;
                    case "getPlane":
                        return plane;
                    case "getBaseX":
                        return baseX;
                    case "getBaseY":
                        return baseY;
                    case "getSizeX":
                    case "getSizeY":
                        return Constants.SCENE_SIZE;
                    case "getCollisionMaps":
                        return maps;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Player fakePlayer(WorldPoint playerPoint) {
        return (Player) Proxy.newProxyInstance(
            Player.class.getClassLoader(),
            new Class<?>[] {Player.class},
            (proxy, method, args) -> {
                if ("getWorldLocation".equals(method.getName())) {
                    return playerPoint;
                }
                return defaultValue(method.getReturnType());
            });
    }

    private static Widget fakeMapWidget(Rectangle bounds, boolean hidden) {
        return (Widget) Proxy.newProxyInstance(
            Widget.class.getClassLoader(),
            new Class<?>[] {Widget.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "isHidden":
                        return hidden;
                    case "getBounds":
                        return new Rectangle(bounds);
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static WorldMap fakeWorldMap(Point center, float zoom, WorldMapData mapData) {
        return (WorldMap) Proxy.newProxyInstance(
            WorldMap.class.getClassLoader(),
            new Class<?>[] {WorldMap.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getWorldMapPosition":
                        return center;
                    case "getWorldMapZoom":
                        return zoom;
                    case "getWorldMapData":
                        return mapData;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Client fakeClient(WorldView worldView, Player player, Widget mapWidget, WorldMap worldMap) {
        return (Client) Proxy.newProxyInstance(
            Client.class.getClassLoader(),
            new Class<?>[] {Client.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getTopLevelWorldView":
                        return worldView;
                    case "getLocalPlayer":
                        return player;
                    case "getWorldMap":
                        return worldMap;
                    case "getWidget":
                        if (args != null && args.length == 1 && args[0] instanceof Integer) {
                            return ((Integer) args[0]) == InterfaceID.Worldmap.MAP_CONTAINER ? mapWidget : null;
                        }
                        return null;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0.0f;
        }
        if (returnType == double.class) {
            return 0.0d;
        }
        return (byte) 0;
    }

    private static final class SessionHarness {
        private static final String ROUTE_ID = "world-map-route";
        private final AutopilotSession session;
        private final MutableStateReader stateReader;

        private SessionHarness(TaskDefinition taskDefinition) {
            GuideCatalog catalog = GuideCatalog.of(
                List.of(taskDefinition), List.of(route(ROUTE_ID, taskDefinition.getId())));
            Gson gson = new GsonBuilder().create();
            InMemoryProfileStorage storage = new InMemoryProfileStorage();
            stateReader = new MutableStateReader();
            AccountStateTracker tracker = new AccountStateTracker(
                catalog,
                stateReader,
                new AccountStateTracker.ProfileDependencies(
                    new BankCacheStore(storage, gson),
                    new TaskOverrideStore(storage, gson),
                    Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)));
            session = new AutopilotSession(
                catalog,
                new AutopilotEngine(catalog, new RequirementEvaluator(catalog)),
                new AutopilotSession.RuntimeCollaborators(tracker, new NoOpNavigationSink()));
            session.configure(ROUTE_ID, false);
        }

        private SessionHarness playerLocation(WorldLocation location) {
            stateReader.playerLocation = Optional.ofNullable(location);
            return this;
        }

        private SessionHarness questState(Quest quest, QuestState state) {
            stateReader.questStates.put(quest, state);
            return this;
        }

        private void startAndSync() {
            session.onLoggedIn();
            session.onGameTick();
        }
    }

    private static final class MutableStateReader implements ClientStateReader {
        private final Map<Quest, QuestState> questStates = new EnumMap<>(Quest.class);
        private Optional<WorldLocation> playerLocation = Optional.empty();

        @Override
        public boolean isLoggedIn() {
            return true;
        }

        @Override
        public boolean isBankOpen() {
            return false;
        }

        @Override
        public int getRealSkillLevel(Skill skill) {
            return 1;
        }

        @Override
        public int getSkillExperience(Skill skill) {
            return 0;
        }

        @Override
        public QuestState getQuestState(Quest quest) {
            return questStates.getOrDefault(quest, QuestState.NOT_STARTED);
        }

        @Override
        public int getVarbitValue(int varbitId) {
            return 0;
        }

        @Override
        public int getVarpValue(int varpId) {
            return 0;
        }

        @Override
        public Optional<Map<Integer, Integer>> readItemContainer(int inventoryId) {
            return Optional.empty();
        }

        @Override
        public Optional<WorldLocation> getPlayerLocation() {
            return playerLocation;
        }
    }

    private static final class NoOpNavigationSink implements NavigationTargetSink {
        @Override
        public void publishTarget(WorldLocation target) {
        }

        @Override
        public void clear() {
        }

        @Override
        public void onTargetConsumerUnavailable() {
        }

        @Override
        public void onTargetConsumerAvailable() {
        }
    }
}
