package com.ironmanautopilot;

import static com.ironmanautopilot.IronmanAutopilotConfig.CONFIG_GROUP;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_ACTIVE_ROUTE_ID;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_ENABLE_SHORTEST_PATH;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_INCLUDE_ALMOST_READY;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.indexed;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.itemContainer;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.scene;
import static com.ironmanautopilot.testsupport.SwingTestComponents.button;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasLabel;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.inject.Guice;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.overlay.BankItemOverlay;
import com.ironmanautopilot.overlay.StepHudOverlay;
import com.ironmanautopilot.overlay.WorldStepOverlay;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import com.ironmanautopilot.ui.AutopilotPanel;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Scene;
import net.runelite.api.Skill;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.AsyncBufferedImage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

final class IronmanAutopilotPluginLifecycleTest {
    private static final WorldPoint CLOAK_DESTINATION = new WorldPoint(2574, 3323, 0);
    private static final WorldPoint NPC_LOCATION =
        new WorldPoint(CLOAK_DESTINATION.getX() + 1, CLOAK_DESTINATION.getY(), CLOAK_DESTINATION.getPlane());
    private static final String SHORTEST_PATH = "shortestpath";
    private static final int DIARY_COINS = 500;

    private final IronmanAutopilotPlugin plugin = new IronmanAutopilotPlugin();
    private final LifecycleClient client = new LifecycleClient();
    private final QueuedClientThread clientThread = new QueuedClientThread();
    private final MutableConfig config = new MutableConfig();
    private final ConfigManager configManager = mock(ConfigManager.class);
    private final ClientToolbar toolbar = mock(ClientToolbar.class);
    private final EventBus eventBus = new EventBus(failure -> {
        throw new AssertionError(failure);
    });
    private final List<Overlay> registered = new ArrayList<>();
    private final List<Overlay> removed = new ArrayList<>();
    private final ShortestPathPeer shortestPath = new ShortestPathPeer(eventBus, clientThread);

    IronmanAutopilotPluginLifecycleTest() {
        OverlayManager overlayManager = mock(OverlayManager.class);
        ItemManager items = mock(ItemManager.class);
        when(items.getImage(anyInt(), anyInt(), anyBoolean()))
            .thenAnswer(call -> new AsyncBufferedImage(clientThread, 36, 32, BufferedImage.TYPE_INT_ARGB));
        when(overlayManager.add(any(Overlay.class))).thenAnswer(call -> registered.add(call.getArgument(0)));
        when(overlayManager.remove(any(Overlay.class))).thenAnswer(call -> removed.add(call.getArgument(0)));
        Guice.createInjector(binder -> {
            binder.bind(Client.class).toInstance(client.mockClient);
            binder.bind(ClientThread.class).toInstance(clientThread);
            binder.bind(IronmanAutopilotConfig.class).toInstance(config);
            binder.bind(EventBus.class).toInstance(eventBus);
            binder.bind(Gson.class).toInstance(new GsonBuilder().create());
            binder.bind(OverlayManager.class).toInstance(overlayManager);
            binder.bind(ConfigManager.class).toInstance(configManager);
            binder.bind(ClientToolbar.class).toInstance(toolbar);
            binder.bind(ItemManager.class).toInstance(items);
            binder.bind(SkillIconManager.class).toInstance(new SkillIconManager());
            binder.bind(SpriteManager.class).toInstance(mock(SpriteManager.class));
        }).injectMembers(plugin);
    }

    @AfterEach
    void detachPlugin() throws Exception {
        if (plugin.getSession().isPresent()) {
            stop();
        }

        clientThread.drain();
        flushEdt();
    }

    @Test
    void startUp_activeRuntime_registersAndRemovesSidebarOnEdt() throws Exception {
        doAnswer(call -> {
            assertTrue(SwingUtilities.isEventDispatchThread());
            return null;
        }).when(toolbar).addNavigation(any(NavigationButton.class));
        doAnswer(call -> {
            assertTrue(SwingUtilities.isEventDispatchThread());
            return null;
        }).when(toolbar).removeNavigation(any(NavigationButton.class));

        start();
        NavigationButton navigation = navigationButton();
        stop();
        flushEdt();

        assertEquals("Ironman Autopilot", navigation.getTooltip());
        assertEquals(5, navigation.getPriority());
        assertEquals(16, navigation.getIcon().getWidth());
        assertTrue(navigation.getPanel() instanceof AutopilotPanel);
        verify(toolbar).removeNavigation(navigation);
    }

    @Test
    void startUp_shutdownBeforeEdtCallback_doesNotRegisterSidebar() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            start();
            stop();
        });
        flushEdt();

        verifyNoInteractions(toolbar);
    }

    @Test
    void onGameTick_loginSnapshot_reachesSidebarThroughSessionListener() throws Exception {
        start();
        clientThread.drain();
        AutopilotPanel panel = panel();
        SwingUtilities.invokeAndWait(() -> assertTrue(hasLabel(panel, "Offline")));

        changeGameState(GameState.LOGGED_IN);
        tick();

        SwingUtilities.invokeAndWait(() -> {
            assertFalse(hasLabel(panel, "Offline"));
            assertTrue(hasLabel(panel, "Open bank once to sync"));
            assertTrue(hasLabel(panel, snapshot().getActiveTask().orElseThrow().getTitle()));
        });
    }

    @Test
    void onConfigChanged_almostReadySetting_updatesDrawerOnEdt() throws Exception {
        startLoggedIn();
        AutopilotPanel panel = panel();
        SwingUtilities.invokeAndWait(() -> {
            panel.showSuggestionsTab();
            button(panel, "Filters").doClick(0);
            assertTrue(button(panel, "Almost ready (1 away)").isSelected());
        });
        config.almostReady = false;

        postConfig(CONFIG_GROUP, KEY_INCLUDE_ALMOST_READY);

        assertEquals(0, clientThread.pending());
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(button(panel, "Almost ready (1 away)").isSelected());
            assertEquals("Filters (1)", button(panel, "Filters (1)").getText());
        });
    }

    @Test
    void clickAlmostReady_sidebarAction_persistsPreferenceOnClientThread() throws Exception {
        startLoggedIn();
        AutopilotPanel panel = panel();
        SwingUtilities.invokeAndWait(() -> {
            panel.showSuggestionsTab();
            button(panel, "Filters").doClick(0);
            button(panel, "Almost ready (1 away)").doClick(0);
        });
        verify(configManager, never()).setConfiguration(CONFIG_GROUP, KEY_INCLUDE_ALMOST_READY, false);
        assertEquals(1, clientThread.pending());

        clientThread.runNext();

        verify(configManager).setConfiguration(CONFIG_GROUP, KEY_INCLUDE_ALMOST_READY, false);
    }

    @Test
    void clickSkip_sidebarAction_changesSessionOnlyWhenClientThreadRuns() throws Exception {
        startLoggedIn();
        AutopilotPanel panel = panel();
        String taskId = snapshot().getActiveTask().orElseThrow().getId();
        SwingUtilities.invokeAndWait(() -> button(panel, "Skip").doClick(0));
        assertFalse(session().getCurrentAccountState().isSkipped(taskId));
        assertEquals(1, clientThread.pending());

        clientThread.runNext();

        assertTrue(session().getCurrentAccountState().isSkipped(taskId));
    }

    @Test
    void clickSkip_queuedAndNewActionsAfterShutdown_leaveDetachedSessionUntouched() throws Exception {
        startLoggedIn();
        AutopilotPanel panel = panel();
        AutopilotSession stopped = session();
        AutopilotSnapshot initial = snapshot();
        SwingUtilities.invokeAndWait(() -> {
            button(panel, "Skip").doClick(0);
            stop();
            button(panel, "Skip").doClick(0);
        });

        assertEquals(2, clientThread.pending());
        clientThread.runNext();

        assertSame(initial, stopped.getLatestSnapshot().orElseThrow());
    }

    @Test
    void updateSidebar_queuedSnapshotAndConfigAfterShutdown_leaveDetachedPanelUntouched() throws Exception {
        startLoggedIn();
        AutopilotPanel panel = panel();
        SwingUtilities.invokeAndWait(() -> {
            panel.showSuggestionsTab();
            button(panel, "Filters").doClick(0);
            config.almostReady = false;
            postConfig(CONFIG_GROUP, KEY_INCLUDE_ALMOST_READY);
            changeGameState(GameState.LOGIN_SCREEN);
            stop();
        });

        SwingUtilities.invokeAndWait(() -> {
            assertFalse(hasLabel(panel, "Offline"));
            assertTrue(button(panel, "Almost ready (1 away)").isSelected());
        });
    }

    @Test
    void shutDown_activePlugin_removesAllOverlaysAndClearsSessionSceneAndPath() {
        startAtCloakClaim();
        AutopilotSession session = session();
        assertEquals(List.of(WorldStepOverlay.class, BankItemOverlay.class, StepHudOverlay.class),
            registered.stream().map(Object::getClass).collect(Collectors.toList()));
        assertEquals(List.of(client.hull), worldOutlines());
        assertEquals(CLOAK_DESTINATION, shortestPath.target);

        stop();
        clientThread.drain();

        assertEquals(registered, removed);
        assertTrue(plugin.getSession().isEmpty());
        assertTrue(plugin.getCatalog().isEmpty());
        assertTrue(session.getLatestSnapshot().isEmpty());
        assertEquals(0, session.getCurrentAccountState().getInventoryQuantity(ItemID.COINS));
        assertNull(shortestPath.target);
        assertEquals(List.of("path", "getTarget", "currentTarget", "clear"), shortestPath.messages);

        // Republish on the detached session so the old overlay can expose a retained scene target.
        session.configure(config.activeRouteId(), false);
        session.onLoggedIn();
        session.onGameTick();
        assertEquals(StepType.TALK_TO_NPC, session.getLatestSnapshot().orElseThrow().getActiveStep().orElseThrow().getType());
        assertEquals(List.of(), worldOutlines());
    }

    @Test
    void startUp_alreadyLoggedIn_queuesLoginSceneSeedAndInitialSnapshot() {
        prepareCloakClaim();
        start();
        assertTrue(session().getLatestSnapshot().isEmpty());
        assertEquals(1, clientThread.pending());

        clientThread.runNext();

        assertEquals(StepType.TALK_TO_NPC, activeStepType());
        assertEquals(DIARY_COINS, session().getCurrentAccountState().getInventoryQuantity(ItemID.COINS));
        assertEquals(List.of(client.hull), worldOutlines());
        assertEquals(List.of("path"), shortestPath.messages);
    }

    @Test
    void onGameStateChanged_coldLogin_startsSessionBeforeTheFirstTick() {
        start();
        clientThread.drain();

        changeGameState(GameState.LOGGED_IN);
        assertTrue(session().getLatestSnapshot().isEmpty());
        tick();

        assertEquals(StepType.DO_QUEST, activeStepType());
    }

    @Test
    void onGameStateChanged_regionReload_hidesThenRestoresSurvivingNpc() {
        startAtCloakClaim();

        changeGameState(GameState.LOADING);
        assertEquals(List.of(), worldOutlines());
        changeGameState(GameState.LOGGED_IN);

        assertEquals(List.of(client.hull), worldOutlines());
    }

    @ParameterizedTest
    @EnumSource(value = GameState.class, names = {"LOGIN_SCREEN", "HOPPING"})
    void onGameStateChanged_leavingGame_clearsSnapshotAndPath(GameState state) {
        startAtCloakClaim();

        changeGameState(state);
        clientThread.drain();

        assertTrue(session().getLatestSnapshot().isEmpty());
        assertNull(shortestPath.target);
        assertEquals(List.of(), worldOutlines());
    }

    @Test
    void onStatChanged_clientAndEventLevelsDiffer_publishesRealLevelAndExperienceOnTick() {
        startLoggedIn();
        AutopilotSnapshot initial = snapshot();
        client.realThievingLevel = 14;

        eventBus.post(new StatChanged(Skill.THIEVING, 1600, 9, 42));

        assertSame(initial, snapshot());
        tick();
        assertNotSame(initial, snapshot());
        AccountState state = session().getCurrentAccountState();
        assertEquals(14, state.getSkillLevel(Skill.THIEVING));
        assertEquals(1600, state.getSkillExperience(Skill.THIEVING));
    }

    @Test
    void onVarbitChanged_diaryCompletionEvent_advancesToCloakClaimOnTick() {
        prepareCloakClaim();
        client.diaryComplete = false;
        start();
        clientThread.drain();
        assertEquals(StepType.NOTE, activeStepType());
        VarbitChanged event = new VarbitChanged();
        event.setVarbitId(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE);
        event.setVarpId(-1);
        event.setValue(1);

        eventBus.post(event);
        tick();

        assertEquals(1, session().getCurrentAccountState().getVarbit(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE));
        assertEquals(StepType.TALK_TO_NPC, activeStepType());
        assertEquals(List.of("path"), shortestPath.messages);
    }

    @Test
    void onItemContainerChanged_inventoryUpdate_publishesItemsOnTick() {
        startLoggedIn();
        ItemContainer inventory = itemContainer(new Item(ItemID.COINS, 40), new Item(ItemID.COINS, 2));

        eventBus.post(new ItemContainerChanged(InventoryID.INV, inventory));
        tick();

        assertEquals(42, session().getCurrentAccountState().getInventoryQuantity(ItemID.COINS));
    }

    @ParameterizedTest
    @MethodSource("ignoredContainerEvents")
    void onItemContainerChanged_ineligibleEvent_doesNotReadItems(GameState gameState, int containerId) {
        client.gameState = gameState;
        start();
        clientThread.drain();
        ItemContainer container = mock(ItemContainer.class);

        eventBus.post(new ItemContainerChanged(containerId, container));

        verify(container, never()).getItems();
    }

    private static Stream<Arguments> ignoredContainerEvents() {
        return Stream.of(
            Arguments.of(GameState.LOGGED_IN, InventoryID.TRADEOFFER),
            Arguments.of(GameState.LOGIN_SCREEN, InventoryID.INV));
    }

    @Test
    void onConfigChanged_routeKey_reconfiguresOnClientThreadAndIgnoresOtherKeysAndGroups() {
        startLoggedIn();
        AutopilotSnapshot initial = snapshot();
        config.routeId = "unknown-route";

        postConfig(CONFIG_GROUP, "showStepHudOverlay");
        postConfig("another-plugin", KEY_ACTIVE_ROUTE_ID);
        assertEquals(0, clientThread.pending());
        postConfig(CONFIG_GROUP, KEY_ACTIVE_ROUTE_ID);
        assertEquals(1, clientThread.pending());
        assertSame(initial, snapshot());
        clientThread.runNext();

        assertNotSame(initial, snapshot());
    }

    @Test
    void onConfigChanged_shortestPathDisabled_clearsOwnedTargetOnClientThread() {
        startAtCloakClaim();
        config.shortestPathEnabled = false;

        postConfig(CONFIG_GROUP, KEY_ENABLE_SHORTEST_PATH);
        assertEquals(1, clientThread.pending());
        assertEquals(CLOAK_DESTINATION, shortestPath.target);
        clientThread.drain();

        assertNull(shortestPath.target);
        assertEquals(List.of("path", "getTarget", "currentTarget", "clear"), shortestPath.messages);
    }

    @Test
    void onPluginChanged_shortestPathRestarts_replaysActiveTargetOnce() {
        startAtCloakClaim();
        Plugin consumer = new ShortestPathPlugin();
        eventBus.post(new PluginChanged(plugin, true));
        assertEquals(0, clientThread.pending());

        eventBus.post(new PluginChanged(consumer, false));
        assertEquals(1, clientThread.pending());
        clientThread.drain();
        session().advanceStep();
        session().rewindStepCursor();
        clientThread.drain();
        assertEquals(List.of("path"), shortestPath.messages);
        shortestPath.target = null;
        eventBus.post(new PluginChanged(consumer, true));
        assertEquals(List.of("path"), shortestPath.messages);
        clientThread.drain();
        tick();

        assertEquals(CLOAK_DESTINATION, shortestPath.target);
        assertEquals(List.of("path", "path"), shortestPath.messages);
    }

    @Test
    void shortestPathResponse_manualTargetAfterAutopilotTarget_preservesManualTargetOnShutdown() {
        startAtCloakClaim();
        WorldPoint manualTarget = new WorldPoint(3200, 3200, 1);
        shortestPath.target = manualTarget;

        stop();
        clientThread.drain();

        assertEquals(manualTarget, shortestPath.target);
        assertEquals(List.of("path", "getTarget", "currentTarget"), shortestPath.messages);
    }

    @Test
    void startUp_callbackFromBeforeRestart_doesNotActivateDetachedSession() {
        prepareCloakClaim();
        start();
        AutopilotSession stopped = session();
        stop();
        start();

        clientThread.runNext();

        assertTrue(stopped.getLatestSnapshot().isEmpty());
        assertTrue(session().getLatestSnapshot().isEmpty());
        assertTrue(shortestPath.messages.isEmpty());
        clientThread.drain();
        assertEquals(CLOAK_DESTINATION, shortestPath.target);
    }

    @Test
    void queuedConfigAndPluginChanges_afterShutdown_leaveDetachedRuntimeUntouched() {
        startAtCloakClaim();
        AutopilotSession stopped = session();
        AutopilotSnapshot initial = snapshot();
        config.routeId = "unknown-route";
        postConfig(CONFIG_GROUP, KEY_ACTIVE_ROUTE_ID);
        eventBus.post(new PluginChanged(new ShortestPathPlugin(), true));
        stop();

        clientThread.runNext();
        clientThread.runNext();

        assertSame(initial, stopped.getLatestSnapshot().orElseThrow());
        assertEquals(List.of("path"), shortestPath.messages);
        clientThread.drain();
    }

    private void start() {
        plugin.startUp();
        eventBus.register(plugin);
    }

    private void stop() {
        eventBus.unregister(plugin);
        plugin.shutDown();
    }

    private void startLoggedIn() {
        client.gameState = GameState.LOGGED_IN;
        start();
        clientThread.drain();
    }

    private void startAtCloakClaim() {
        prepareCloakClaim();
        start();
        clientThread.drain();
    }

    private void prepareCloakClaim() {
        client.gameState = GameState.LOGGED_IN;
        client.questsFinished = true;
        client.diaryComplete = true;
        client.inventory = itemContainer(new Item(ItemID.COINS, DIARY_COINS));
    }

    private void changeGameState(GameState state) {
        client.gameState = state;
        GameStateChanged event = new GameStateChanged();
        event.setGameState(state);
        eventBus.post(event);
    }

    private void tick() {
        eventBus.post(new GameTick());
    }

    private void postConfig(String group, String key) {
        ConfigChanged event = new ConfigChanged();
        event.setGroup(group);
        event.setKey(key);
        eventBus.post(event);
    }

    private AutopilotSession session() {
        return plugin.getSession().orElseThrow();
    }

    private NavigationButton navigationButton() throws Exception {
        flushEdt();
        ArgumentCaptor<NavigationButton> capture = ArgumentCaptor.forClass(NavigationButton.class);
        verify(toolbar).addNavigation(capture.capture());
        return capture.getValue();
    }

    private AutopilotPanel panel() throws Exception {
        return (AutopilotPanel) navigationButton().getPanel();
    }

    private static void flushEdt() throws Exception {
        SwingUtilities.invokeAndWait(() -> {});
    }

    private AutopilotSnapshot snapshot() {
        return session().getLatestSnapshot().orElseThrow();
    }

    private StepType activeStepType() {
        return snapshot().getActiveStep().orElseThrow().getType();
    }

    private List<Shape> worldOutlines() {
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            registered.get(0).render(graphics.graphics());
            return graphics.outlines();
        }
    }

    @PluginDescriptor(name = "Shortest Path")
    private static final class ShortestPathPlugin extends Plugin {
    }

    private static final class MutableConfig implements IronmanAutopilotConfig {
        private String routeId = IronmanAutopilotConfig.super.activeRouteId();
        private boolean shortestPathEnabled = true;
        private boolean almostReady = true;

        @Override
        public String activeRouteId() {
            return routeId;
        }

        @Override
        public boolean enableShortestPathInterop() {
            return shortestPathEnabled;
        }

        @Override
        public boolean includeAlmostReadySuggestions() {
            return almostReady;
        }
    }

    private static final class QueuedClientThread extends ClientThread {
        private final Queue<Runnable> queue = new ArrayDeque<>();
        private boolean onClientThread;

        @Override
        public void invoke(Runnable callback) {
            if (onClientThread) {
                callback.run();
            } else {
                queue.add(callback);
            }
        }

        @Override
        public void invokeLater(Runnable callback) {
            queue.add(callback);
        }

        private int pending() {
            return queue.size();
        }

        private void runNext() {
            onClientThread = true;
            try {
                queue.remove().run();
            } finally {
                onClientThread = false;
            }
        }

        private void drain() {
            while (!queue.isEmpty()) {
                runNext();
            }
        }
    }

    private static final class ShortestPathPeer {
        private final List<String> messages = new ArrayList<>();
        private WorldPoint target;

        private ShortestPathPeer(EventBus eventBus, ClientThread clientThread) {
            eventBus.register(PluginMessage.class, message -> {
                if (!SHORTEST_PATH.equals(message.getNamespace())) {
                    return;
                }

                messages.add(message.getName());
                switch (message.getName()) {
                    case "path":
                        clientThread.invokeLater(() -> target = (WorldPoint) message.getData().get("target"));
                        break;
                    case "getTarget":
                        clientThread.invokeLater(() -> eventBus.post(new PluginMessage(
                            SHORTEST_PATH, "currentTarget", Map.of(
                                "id", message.getData().get("id"),
                                "set", target != null,
                                "target", target == null ? List.of() : List.of(target)))));
                        break;
                    case "clear":
                        clientThread.invokeLater(() -> target = null);
                        break;
                    case "currentTarget":
                        break;
                    default:
                        throw new AssertionError("Unexpected Shortest Path message " + message.getName());
                }
            }, 0);
        }
    }

    private static final class LifecycleClient {
        private GameState gameState = GameState.LOGIN_SCREEN;
        private ItemContainer inventory;
        private int realThievingLevel = 10;
        private boolean questsFinished;
        private boolean diaryComplete;
        private final Shape hull = new Rectangle(20, 20, 24, 36);
        private final Client mockClient = mock(Client.class);

        private LifecycleClient() {
            WorldView world = worldWithTwoPints();
            when(mockClient.getTopLevelWorldView()).thenReturn(world);
            when(mockClient.getGameState()).thenAnswer(invocation -> gameState);
            when(mockClient.getRealSkillLevel(any(Skill.class)))
                .thenAnswer(invocation -> invocation.getArgument(0) == Skill.THIEVING ? realThievingLevel : 1);
            when(mockClient.getIntStack()).thenAnswer(invocation -> new int[] {questsFinished ? 2 : 1});
            when(mockClient.getVarbitValue(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE))
                .thenAnswer(invocation -> diaryComplete ? 1 : 0);
            when(mockClient.getItemContainer(InventoryID.INV)).thenAnswer(invocation -> inventory);
        }

        private WorldView worldWithTwoPints() {
            WorldView world = mock(WorldView.class);
            when(world.getBaseX()).thenReturn(NPC_LOCATION.getX());
            when(world.getBaseY()).thenReturn(NPC_LOCATION.getY());
            when(world.getSizeX()).thenReturn(Constants.SCENE_SIZE);
            when(world.getSizeY()).thenReturn(Constants.SCENE_SIZE);
            Scene emptyScene = scene(new Tile[0][][]);
            when(world.getScene()).thenReturn(emptyScene);

            int npcIndex = 4;
            NPC twoPints = mock(NPC.class);
            when(twoPints.getId()).thenReturn(NpcID.ARDY_TWOPINTS_DIARY);
            when(twoPints.getIndex()).thenReturn(npcIndex);
            when(twoPints.getWorldView()).thenReturn(world);
            when(twoPints.getWorldLocation()).thenReturn(NPC_LOCATION);
            when(twoPints.getConvexHull()).thenReturn(hull);
            doReturn(indexed(Map.of(npcIndex, twoPints))).when(world).npcs();
            return world;
        }
    }
}
