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
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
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
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import org.junit.jupiter.api.Test;

final class MinimapGuidanceOverlayTest {
    private static final int BASE_X = 3150;
    private static final int BASE_Y = 3150;
    private static final int GROUND_PLANE = 0;
    private static final WorldPoint PLAYER_POINT = new WorldPoint(3200, 3200, GROUND_PLANE);
    private static final WorldLocation PLAYER_LOCATION = new WorldLocation(3200, 3200, GROUND_PLANE);
    private static final WorldLocation IN_SCENE_TARGET = new WorldLocation(3205, 3200, GROUND_PLANE);
    private static final WorldLocation OFF_SCENE_TARGET = new WorldLocation(3400, 3200, GROUND_PLANE);
    private static final Rectangle MINIMAP_BOUNDS = new Rectangle(120, 40, 150, 150);

    @Test
    void render_offSceneTarget_drawsRimArrowAndRestoresGraphicsState() {
        SessionHarness harness = new SessionHarness(goToTask(OFF_SCENE_TARGET))
            .playerLocation(PLAYER_LOCATION);
        harness.startAndSync();
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Widget minimapWidget = fakeMinimapWidget(MINIMAP_BOUNDS, false);
        Client client = fakeClient(worldView, fakePlayer(worldView, PLAYER_POINT), minimapWidget);
        MinimapGuidanceOverlay overlay = new MinimapGuidanceOverlay(
            client, config(true, true), harness.session, new ScenePathfinder());

        try (RecordingGraphics recording = new RecordingGraphics()) {
            Graphics2D graphics = recording.graphics();
            Rectangle initialClip = new Rectangle(0, 0, 320, 240);
            Stroke initialStroke = new BasicStroke(3.0f);
            Color initialColor = Color.MAGENTA;
            graphics.setClip(initialClip);
            graphics.setStroke(initialStroke);
            graphics.setColor(initialColor);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

            assertNull(overlay.render(graphics));

            long arrowShaftOutlines = recording.outlines().stream()
                .filter(Line2D.class::isInstance)
                .count();
            long rimArrowFills = recording.fills().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .filter(polygon -> polygon.npoints == 3)
                .count();
            long rimArrowOutlines = recording.outlines().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .filter(polygon -> polygon.npoints == 3)
                .count();
            assertEquals(2, arrowShaftOutlines);
            assertEquals(2, rimArrowFills);
            assertEquals(2, rimArrowOutlines);
            assertTrue(recording.outlines().stream().noneMatch(Path2D.class::isInstance));
            assertEquals(initialClip, graphics.getClipBounds());
            assertSame(initialStroke, graphics.getStroke());
            assertSame(initialColor, graphics.getColor());
            assertEquals(
                RenderingHints.VALUE_ANTIALIAS_OFF,
                graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING));
        }
    }

    @Test
    void render_offSceneWestTargetWithDiagonalCameraYawTarget_drawsArrowAtTopRightRim() {
        WorldLocation westTarget = new WorldLocation(3000, 3200, GROUND_PLANE);
        SessionHarness harness = new SessionHarness(goToTask(westTarget))
            .playerLocation(PLAYER_LOCATION);
        harness.startAndSync();
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Widget minimapWidget = fakeMinimapWidget(MINIMAP_BOUNDS, false);
        Client client = fakeClient(worldView, fakePlayer(worldView, PLAYER_POINT), minimapWidget, 6144);
        MinimapGuidanceOverlay overlay = new MinimapGuidanceOverlay(
            client, config(true, true), harness.session, new ScenePathfinder());
        BufferedImage image = new BufferedImage(320, 240, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();

        try {
            assertNull(overlay.render(graphics));
        } finally {
            graphics.dispose();
        }

        assertEquals(new Color(0, 217, 255).getRGB(), image.getRGB(240, 70));
        assertEquals(0, image.getRGB(130, 115));
    }

    @Test
    void render_inSceneTargetWithBuiltInPathEnabled_drawsPathSegmentsAndTargetArrow() {
        SessionHarness harness = new SessionHarness(goToTask(IN_SCENE_TARGET))
            .playerLocation(PLAYER_LOCATION);
        harness.startAndSync();
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Widget minimapWidget = fakeMinimapWidget(MINIMAP_BOUNDS, false);
        Client client = fakeClient(worldView, fakePlayer(worldView, PLAYER_POINT), minimapWidget);
        MinimapGuidanceOverlay overlay = new MinimapGuidanceOverlay(
            client, config(true, true), harness.session, new ScenePathfinder());

        try (RecordingGraphics recording = new RecordingGraphics()) {
            assertNull(overlay.render(recording.graphics()));

            long pathDraws = recording.outlines().stream().filter(Path2D.class::isInstance).count();
            long targetArrowShafts = recording.outlines().stream().filter(Line2D.class::isInstance).count();
            long targetArrowHeads = recording.fills().stream()
                .filter(Polygon.class::isInstance)
                .map(Polygon.class::cast)
                .filter(polygon -> polygon.npoints == 3)
                .count();
            assertEquals(2, pathDraws);
            assertEquals(2, targetArrowShafts);
            assertEquals(2, targetArrowHeads);
        }
    }

    @Test
    void render_inSceneTargetWithBuiltInPathDisabled_drawsTargetArrowWithoutPath() {
        SessionHarness harness = new SessionHarness(goToTask(IN_SCENE_TARGET))
            .playerLocation(PLAYER_LOCATION);
        harness.startAndSync();
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Widget minimapWidget = fakeMinimapWidget(MINIMAP_BOUNDS, false);
        Client client = fakeClient(worldView, fakePlayer(worldView, PLAYER_POINT), minimapWidget);
        MinimapGuidanceOverlay overlay = new MinimapGuidanceOverlay(
            client, config(true, false), harness.session, new ScenePathfinder());

        try (RecordingGraphics recording = new RecordingGraphics()) {
            assertNull(overlay.render(recording.graphics()));

            assertEquals(0, recording.outlines().stream().filter(Path2D.class::isInstance).count());
            assertEquals(2, recording.outlines().stream().filter(Line2D.class::isInstance).count());
            assertEquals(2, recording.fills().stream().filter(Polygon.class::isInstance).count());
        }
    }

    @Test
    void render_disabledPausedOfflineOrYielded_drawsNothing() {
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Widget minimapWidget = fakeMinimapWidget(MINIMAP_BOUNDS, false);
        Client client = fakeClient(worldView, fakePlayer(worldView, PLAYER_POINT), minimapWidget);

        SessionHarness activeHarness = new SessionHarness(goToTask(OFF_SCENE_TARGET))
            .playerLocation(PLAYER_LOCATION);
        activeHarness.startAndSync();

        // Config disabled.
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new MinimapGuidanceOverlay(client, config(false, true), activeHarness.session, new ScenePathfinder())
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Paused guidance.
        activeHarness.session.setGuidancePaused(true);
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new MinimapGuidanceOverlay(client, config(true, true), activeHarness.session, new ScenePathfinder())
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Offline session (never logged in).
        SessionHarness offlineHarness = new SessionHarness(goToTask(OFF_SCENE_TARGET));
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new MinimapGuidanceOverlay(client, config(true, true), offlineHarness.session, new ScenePathfinder())
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        // Yielded to Quest Helper.
        TaskDefinition questTask = task("quest-yield")
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Finish quest")
                .quest(Quest.COOKS_ASSISTANT)
                .worldPoint(OFF_SCENE_TARGET)
                .build()))
            .build();
        SessionHarness yieldedHarness = new SessionHarness(questTask)
            .questState(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS)
            .playerLocation(PLAYER_LOCATION);
        yieldedHarness.startAndSync();
        try (RecordingGraphics recording = new RecordingGraphics()) {
            new MinimapGuidanceOverlay(client, config(true, true), yieldedHarness.session, new ScenePathfinder())
                .render(recording.graphics());

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }
    }

    @Test
    void render_offSceneTargetDuringBlinkOffPhase_hidesArrowUntilNextCycle() {
        SessionHarness harness = new SessionHarness(goToTask(OFF_SCENE_TARGET))
            .playerLocation(PLAYER_LOCATION);
        harness.startAndSync();
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Widget minimapWidget = fakeMinimapWidget(MINIMAP_BOUNDS, false);
        Player player = fakePlayer(worldView, PLAYER_POINT);
        Client blinkOffClient = (Client) Proxy.newProxyInstance(
            Client.class.getClassLoader(),
            new Class<?>[] {Client.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getTopLevelWorldView":
                        return worldView;
                    case "getLocalPlayer":
                        return player;
                    case "getGameCycle":
                        return 15;
                    case "getWidget":
                        if (args != null && args.length == 1 && args[0] instanceof Integer) {
                            return ((Integer) args[0]) == InterfaceID.ToplevelOsrsStretch.MINIMAP ? minimapWidget : null;
                        }
                        return null;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
        MinimapGuidanceOverlay overlay = new MinimapGuidanceOverlay(
            blinkOffClient, config(true, true), harness.session, new ScenePathfinder());

        try (RecordingGraphics recording = new RecordingGraphics()) {
            assertNull(overlay.render(recording.graphics()));
            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }
    }

    @Test
    void render_hiddenOrMissingMinimapWidget_returnsNullWithoutDrawing() {
        SessionHarness harness = new SessionHarness(goToTask(OFF_SCENE_TARGET))
            .playerLocation(PLAYER_LOCATION);
        harness.startAndSync();
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Player player = fakePlayer(worldView, PLAYER_POINT);

        Client missingWidgetClient = fakeClient(worldView, player, null);
        try (RecordingGraphics recording = new RecordingGraphics()) {
            assertNull(new MinimapGuidanceOverlay(
                missingWidgetClient, config(true, true), harness.session, new ScenePathfinder())
                .render(recording.graphics()));

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }

        Client hiddenWidgetClient = fakeClient(worldView, player, fakeMinimapWidget(MINIMAP_BOUNDS, true));
        try (RecordingGraphics recording = new RecordingGraphics()) {
            assertNull(new MinimapGuidanceOverlay(
                hiddenWidgetClient, config(true, true), harness.session, new ScenePathfinder())
                .render(recording.graphics()));

            assertTrue(recording.outlines().isEmpty());
            assertTrue(recording.fills().isEmpty());
        }
    }

    private static TaskDefinition goToTask(WorldLocation target) {
        return task("travel-task")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Travel to destination")
                .worldPoint(target)
                .build()))
            .build();
    }

    private static IronmanAutopilotConfig config(boolean showMinimapGuidance, boolean showBuiltInPath) {
        return new IronmanAutopilotConfig() {
            @Override
            public boolean showMinimapGuidance() {
                return showMinimapGuidance;
            }

            @Override
            public boolean showBuiltInPath() {
                return showBuiltInPath;
            }
        };
    }

    private static WorldView fakeWorldView(int baseX, int baseY, int plane) {
        CollisionData[] collisionMaps = new CollisionData[4];
        int[][] openFlags = new int[Constants.SCENE_SIZE][Constants.SCENE_SIZE];
        collisionMaps[plane] = () -> openFlags;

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
                        return collisionMaps;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Player fakePlayer(WorldView worldView, WorldPoint playerPoint) {
        LocalPoint localFocus = LocalPoint.fromWorld(worldView, playerPoint);
        return (Player) Proxy.newProxyInstance(
            Player.class.getClassLoader(),
            new Class<?>[] {Player.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getWorldLocation":
                        return playerPoint;
                    case "getWorldView":
                        return worldView;
                    case "getCameraFocus":
                    case "getLocalLocation":
                        return localFocus;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Widget fakeMinimapWidget(Rectangle bounds, boolean hidden) {
        return (Widget) Proxy.newProxyInstance(
            Widget.class.getClassLoader(),
            new Class<?>[] {Widget.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "isHidden":
                        return hidden;
                    case "getBounds":
                        return new Rectangle(bounds);
                    case "getCanvasLocation":
                        return new Point(bounds.x, bounds.y);
                    case "getWidth":
                        return bounds.width;
                    case "getHeight":
                        return bounds.height;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Client fakeClient(WorldView worldView, Player player, Widget minimapWidget) {
        return fakeClient(worldView, player, minimapWidget, 0);
    }

    private static Client fakeClient(WorldView worldView, Player player, Widget minimapWidget, int cameraYawTarget) {
        return (Client) Proxy.newProxyInstance(
            Client.class.getClassLoader(),
            new Class<?>[] {Client.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getTopLevelWorldView":
                        return worldView;
                    case "getLocalPlayer":
                    case "getCameraFocusEntity":
                        return player;
                    case "getMinimapZoom":
                        return 4.0d;
                    case "isResized":
                        return false;
                    case "getCameraYaw":
                        return 0;
                    case "getCameraYawTarget":
                        return cameraYawTarget;
                    case "getWidget":
                        if (args != null && args.length == 1) {
                            if (args[0] instanceof Integer) {
                                int widgetId = (Integer) args[0];
                                return widgetId == InterfaceID.Toplevel.MINIMAP ? minimapWidget : null;
                            }
                            return minimapWidget;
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
        private static final String ROUTE_ID = "minimap-route";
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
