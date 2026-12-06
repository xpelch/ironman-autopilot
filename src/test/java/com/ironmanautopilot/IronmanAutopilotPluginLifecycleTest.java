package com.ironmanautopilot;

import static com.ironmanautopilot.IronmanAutopilotConfig.CONFIG_GROUP;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_ACTIVE_ROUTE_ID;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_ENABLE_SHORTEST_PATH;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_INCLUDE_ALMOST_READY;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_SHOW_BANK_FILTER_TAB;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_SHOW_BUILT_IN_PATH;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_SHOW_HINT_ARROW;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_SHOW_MINIMAP_GUIDANCE;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_SHOW_WIDGET_HIGHLIGHTS;
import static com.ironmanautopilot.IronmanAutopilotConfig.KEY_SHOW_WORLD_MAP_PIN;
import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.indexed;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.itemContainer;
import static com.ironmanautopilot.testsupport.RuneLiteFakes.scene;
import static com.ironmanautopilot.testsupport.SwingTestComponents.button;
import static com.ironmanautopilot.testsupport.SwingTestComponents.find;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasLabel;
import static com.ironmanautopilot.testsupport.SwingTestComponents.suggestionCard;
import static com.ironmanautopilot.ui.theme.OsrsTheme.OSRS_YELLOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.inject.Guice;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.overlay.BankItemOverlay;
import com.ironmanautopilot.overlay.StepHudOverlay;
import com.ironmanautopilot.overlay.WorldStepOverlay;
import com.ironmanautopilot.overlay.bank.AutopilotBankTabController;
import com.ironmanautopilot.overlay.bank.BankTabSummaryOverlay;
import com.ironmanautopilot.overlay.highlight.ActionItemHighlightOverlay;
import com.ironmanautopilot.overlay.highlight.DialogChoiceHighlightOverlay;
import com.ironmanautopilot.overlay.highlight.SpellbookHighlightOverlay;
import com.ironmanautopilot.overlay.navigation.MinimapGuidanceOverlay;
import com.ironmanautopilot.overlay.navigation.WorldMapLineOverlay;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import com.ironmanautopilot.ui.AutopilotPanel;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.NPCComposition;
import net.runelite.api.GameObject;
import net.runelite.api.WallObject;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GroundObject;
import net.runelite.api.TileObject;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Scene;
import net.runelite.api.ScriptID;
import net.runelite.api.Skill;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.events.WallObjectDespawned;
import net.runelite.api.events.DecorativeObjectSpawned;
import net.runelite.api.events.DecorativeObjectDespawned;
import net.runelite.api.events.GroundObjectSpawned;
import net.runelite.api.events.GroundObjectDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetItem;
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
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.outline.ModelOutlineRenderer;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import net.runelite.client.util.AsyncBufferedImage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

final class IronmanAutopilotPluginLifecycleTest {
    private static final WorldPoint CLOAK_DESTINATION = new WorldPoint(2574, 3323, 0);
    private static final WorldPoint NPC_LOCATION =
        new WorldPoint(CLOAK_DESTINATION.getX() + 1, CLOAK_DESTINATION.getY(), CLOAK_DESTINATION.getPlane());
    private static final String SHORTEST_PATH = "shortestpath";
    private static final int DIARY_COINS = 500;
    private static final String CLOAK_TASK = "unlock_ardougne_cloak_1";
    private static final String FAIRY_TASK = "unlock_fairy_rings";
    private static final String WATERFALL_TITLE = "Complete Waterfall Quest";
    private static final String CLOAK_TITLE = "Unlock Ardougne Cloak 1";
    private static final String FAIRY_TITLE = "Unlock Fairy Rings";
    private static final String TEST_ROUTE_ID = "bruhsailer";
    private static final int FAIRY_RING_UNLOCK_PROGRESS = 40;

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
    private final List<WorldMapPoint> mapPins = new ArrayList<>();
    private final List<Shape> outlinedShapes = new ArrayList<>();
    private final BankSearch bankSearch = mock(BankSearch.class);
    private final ShortestPathPeer shortestPath = new ShortestPathPeer(eventBus, clientThread);

    IronmanAutopilotPluginLifecycleTest() {
        OverlayManager overlayManager = mock(OverlayManager.class);
        ModelOutlineRenderer modelOutlineRenderer = mock(ModelOutlineRenderer.class);
        doAnswer(call -> {
            Actor actor = call.getArgument(0);
            if (actor != null && actor.getConvexHull() != null) {
                outlinedShapes.add(actor.getConvexHull());
            }
            return null;
        }).when(modelOutlineRenderer).drawOutline(any(Actor.class), anyInt(), any(), anyInt());
        WorldMapPointManager mapManager = mock(WorldMapPointManager.class);
        doAnswer(call -> mapPins.add(call.getArgument(0))).when(mapManager).add(any());
        doAnswer(call -> mapPins.removeIf(call.getArgument(0))).when(mapManager).removeIf(any());
        ItemManager items = mock(ItemManager.class);
        when(items.canonicalize(anyInt())).thenAnswer(call -> call.getArgument(0));
        when(items.getImage(anyInt(), anyInt(), anyBoolean()))
            .thenAnswer(call -> new AsyncBufferedImage(clientThread, 36, 32, BufferedImage.TYPE_INT_ARGB));
        when(overlayManager.add(any(Overlay.class))).thenAnswer(call -> registered.add(call.getArgument(0)));
        when(overlayManager.remove(any(Overlay.class))).thenAnswer(call -> removed.add(call.getArgument(0)));
        doAnswer(call -> {
            String previous = config.routeId;
            config.routeId = call.getArgument(2);
            postConfigChange(KEY_ACTIVE_ROUTE_ID, previous, config.routeId);
            return null;
        }).when(configManager).setConfiguration(
            eq(CONFIG_GROUP), eq(KEY_ACTIVE_ROUTE_ID), any(String.class));
        doAnswer(call -> {
            boolean previous = config.almostReady;
            config.almostReady = call.getArgument(2);
            postConfigChange(KEY_INCLUDE_ALMOST_READY, Boolean.toString(previous), Boolean.toString(config.almostReady));
            return null;
        }).when(configManager).setConfiguration(
            eq(CONFIG_GROUP), eq(KEY_INCLUDE_ALMOST_READY), anyBoolean());
        Guice.createInjector(binder -> {
            binder.bind(Client.class).toInstance(client.mockClient);
            binder.bind(ClientThread.class).toInstance(clientThread);
            binder.bind(IronmanAutopilotConfig.class).toInstance(config);
            binder.bind(EventBus.class).toInstance(eventBus);
            binder.bind(Gson.class).toInstance(new GsonBuilder().create());
            binder.bind(OverlayManager.class).toInstance(overlayManager);
            binder.bind(ModelOutlineRenderer.class).toInstance(modelOutlineRenderer);
            binder.bind(BankSearch.class).toInstance(bankSearch);
            binder.bind(WorldMapPointManager.class).toInstance(mapManager);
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
    void guidanceLifecycle_questBeginsAndFinishes_yieldsAndRestoresEveryChannel() {
        NPC targetNpc = startQuestGuidance();
        assertSame(targetNpc, client.hintNpc);
        assertEquals(CLOAK_DESTINATION, mapPins.get(0).getWorldPoint());
        assertEquals(CLOAK_DESTINATION, shortestPath.target);
        assertEquals(List.of(client.hull), worldOutlines());

        client.questInProgress = true;
        eventBus.post(new VarbitChanged());
        tick();
        clientThread.drain();
        assertTrue(snapshot().isGuidanceYieldedToQuestHelper());
        assertNull(client.hintNpc);
        assertTrue(mapPins.isEmpty());
        assertTrue(worldOutlines().isEmpty());
        assertNull(shortestPath.target);

        session().setGuidancePaused(true);
        session().setGuidancePaused(false);
        clientThread.drain();
        assertNull(client.hintNpc);
        assertNull(client.hintPoint);
        assertTrue(mapPins.isEmpty());
        assertNull(shortestPath.target);

        client.questsFinished = true;
        eventBus.post(new VarbitChanged());
        tick();
        clientThread.drain();
        WorldPoint nextPoint = new WorldPoint(CLOAK_DESTINATION.getX() + 5, CLOAK_DESTINATION.getY() + 5, 0);
        assertFalse(snapshot().isGuidanceYieldedToQuestHelper());
        assertEquals(nextPoint, client.hintPoint);
        assertEquals(nextPoint, mapPins.get(0).getWorldPoint());
        assertEquals(nextPoint, shortestPath.target);
    }

    private NPC startQuestGuidance() {
        String taskId = "quest-start";
        WorldLocation questStart = new WorldLocation(CLOAK_DESTINATION.getX(), CLOAK_DESTINATION.getY(), 0);
        WorldLocation nextDestination = new WorldLocation(CLOAK_DESTINATION.getX() + 5, CLOAK_DESTINATION.getY() + 5, 0);
        TaskDefinition questTask = task(taskId).steps(List.of(
            StepDefinition.builder(StepType.DO_QUEST, "Start the quest")
                .quest(Quest.WATERFALL_QUEST).worldPoint(questStart)
                .npcIds(List.of(NpcID.ARDY_TWOPINTS_DIARY)).build(),
            StepDefinition.builder(StepType.GO_TO, "Continue the route").worldPoint(nextDestination).build())).build();
        GuideCatalog catalog = GuideCatalog.of(List.of(questTask), List.of(route(TEST_ROUTE_ID, taskId)));
        client.gameState = GameState.LOGGED_IN;
        start(catalog);
        clientThread.drain();
        return client.mockClient.getTopLevelWorldView().npcs().byIndex(4);
    }

    @Test
    void guidanceLifecycle_npcDespawnAndSpawn_refreshesArrow() {
        NPC targetNpc = startQuestGuidance();
        eventBus.post(new NpcDespawned(targetNpc));
        assertEquals(CLOAK_DESTINATION, client.hintPoint);
        eventBus.post(new NpcSpawned(targetNpc));
        assertSame(targetNpc, client.hintNpc);
    }

    @Test
    void guidanceLifecycle_regionReload_restoresNpcArrow() {
        NPC targetNpc = startQuestGuidance();
        changeGameState(GameState.LOADING);
        assertNull(client.hintNpc);
        changeGameState(GameState.LOGGED_IN);
        assertSame(targetNpc, client.hintNpc);
    }

    @Test
    void guidanceLifecycle_hintArrowConfig_togglesOnlyArrow() {
        NPC targetNpc = startQuestGuidance();
        config.hintArrow = false;
        postConfig(CONFIG_GROUP, KEY_SHOW_HINT_ARROW);
        assertSame(targetNpc, client.hintNpc);
        clientThread.drain();
        assertNull(client.hintNpc);
        assertEquals(1, mapPins.size());
        config.hintArrow = true;
        postConfig(CONFIG_GROUP, KEY_SHOW_HINT_ARROW);
        clientThread.drain();
        assertSame(targetNpc, client.hintNpc);
    }

    @Test
    void guidanceLifecycle_mapPinConfig_togglesOnlyMapPin() {
        NPC targetNpc = startQuestGuidance();
        config.worldMapPin = false;
        postConfig(CONFIG_GROUP, KEY_SHOW_WORLD_MAP_PIN);
        assertEquals(1, mapPins.size());
        clientThread.drain();
        assertTrue(mapPins.isEmpty());
        assertSame(targetNpc, client.hintNpc);
        config.worldMapPin = true;
        postConfig(CONFIG_GROUP, KEY_SHOW_WORLD_MAP_PIN);
        clientThread.drain();
        assertEquals(1, mapPins.size());
    }

    @Test
    void guidanceLifecycle_logoutAndLogin_restoresNextDestination() {
        startQuestGuidance();
        client.questsFinished = true;
        eventBus.post(new VarbitChanged());
        tick();
        clientThread.drain();
        WorldPoint nextPoint = new WorldPoint(CLOAK_DESTINATION.getX() + 5, CLOAK_DESTINATION.getY() + 5, 0);
        changeGameState(GameState.LOGIN_SCREEN);
        clientThread.drain();
        assertNull(client.hintPoint);
        assertTrue(mapPins.isEmpty());
        assertNull(shortestPath.target);
        changeGameState(GameState.LOGGED_IN);
        tick();
        clientThread.drain();
        assertEquals(nextPoint, client.hintPoint);
        assertEquals(1, mapPins.size());
    }

    @Test
    void guidanceLifecycle_shutdown_clearsGuidance() {
        startQuestGuidance();
        stop();
        clientThread.drain();
        assertNull(client.hintNpc);
        assertNull(client.hintPoint);
        assertTrue(mapPins.isEmpty());
        assertNull(shortestPath.target);
    }

    @Test
    void guidanceLifecycle_startUpAndShutDown_registersAndRemovesAllNineOverlays() {
        startAtCloakClaim();
        assertEquals(9, registered.size());
        assertTrue(registered.stream().anyMatch(WorldStepOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(BankItemOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(StepHudOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(MinimapGuidanceOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(WorldMapLineOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(BankTabSummaryOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(ActionItemHighlightOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(SpellbookHighlightOverlay.class::isInstance));
        assertTrue(registered.stream().anyMatch(DialogChoiceHighlightOverlay.class::isInstance));

        stop();
        assertEquals(registered, removed);
    }

    @Test
    void guidanceLifecycle_offSceneDestination_clearsNativeHintArrowWhileKeepingMapPin() {
        WorldLocation offSceneLocation = new WorldLocation(3200, 3200, 0);
        TaskDefinition distantTask = task("distant").steps(List.of(
            StepDefinition.builder(StepType.GO_TO, "Travel to Lumbridge")
                .worldPoint(offSceneLocation)
                .build())).build();
        client.gameState = GameState.LOGGED_IN;
        start(GuideCatalog.of(List.of(distantTask), List.of(route(TEST_ROUTE_ID, distantTask.getId()))));
        clientThread.drain();

        assertNull(client.hintNpc);
        assertNull(client.hintPoint);
        assertEquals(new WorldPoint(3200, 3200, 0), mapPins.get(0).getWorldPoint());
        assertEquals(new WorldPoint(3200, 3200, 0), shortestPath.target);
    }

    @Test
    void bankTabLifecycle_eventsPriorityConfigAndShutdown_filterAndCleanUpReliably() {
        startAtCloakClaim();
        Widget bankUniverse = mock(Widget.class);
        Widget bankTitle = mock(Widget.class);
        Widget tabBackground = mock(Widget.class);
        Widget tabIcon = mock(Widget.class);
        when(bankUniverse.createChild(anyInt())).thenReturn(tabBackground, tabIcon);
        when(client.mockClient.getWidget(InterfaceID.Bankmain.UNIVERSE)).thenReturn(bankUniverse);
        when(client.mockClient.getWidget(InterfaceID.Bankmain.TITLE)).thenReturn(bankTitle);

        // Register a default-priority subscriber simulating BankTagsPlugin clearing getSearchingTagTab to 0.
        Object defaultPriorityPeer = new Object() {
            @net.runelite.client.eventbus.Subscribe
            public void onScriptCallbackEvent(ScriptCallbackEvent event) {
                if (AutopilotBankTabController.SEARCHING_TAG_TAB_CALLBACK.equals(event.getEventName())) {
                    int[] stack = client.mockClient.getIntStack();
                    int size = client.mockClient.getIntStackSize();
                    if (stack != null && size >= 1) {
                        stack[size - 1] = 0;
                    }
                }
            }
        };
        eventBus.register(defaultPriorityPeer);

        try {
            WidgetLoaded bankLoaded = new WidgetLoaded();
            bankLoaded.setGroupId(InterfaceID.BANKMAIN);
            eventBus.post(bankLoaded);

            MenuOptionClicked toggleClick = mock(MenuOptionClicked.class);
            when(toggleClick.getWidget()).thenReturn(tabIcon);
            when(toggleClick.getMenuOption()).thenReturn(AutopilotBankTabController.ACTION_VIEW_TAB);
            eventBus.post(toggleClick);
            clientThread.drain();
            verify(bankSearch).reset(true);

            // Simulate CS2 BANKMAIN_BUILD calling BANKMAIN_SEARCHING before callbacks and BANKMAIN_FINISHBUILDING.
            eventBus.post(new ScriptPostFired(ScriptID.BANKMAIN_BUILD));
            eventBus.post(new ScriptPostFired(ScriptID.BANKMAIN_SEARCHING));

            int[] searchingStack = new int[] {0};
            when(client.mockClient.getIntStack()).thenReturn(searchingStack);
            when(client.mockClient.getIntStackSize()).thenReturn(1);
            ScriptCallbackEvent searchingTagTab = new ScriptCallbackEvent();
            searchingTagTab.setEventName(AutopilotBankTabController.SEARCHING_TAG_TAB_CALLBACK);
            eventBus.post(searchingTagTab);
            assertEquals(1, searchingStack[0]);

            int[] filterStack = new int[] {1, ItemID.COINS};
            when(client.mockClient.getIntStack()).thenReturn(filterStack);
            when(client.mockClient.getIntStackSize()).thenReturn(2);
            ScriptCallbackEvent filterMatch = new ScriptCallbackEvent();
            filterMatch.setEventName(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK);
            eventBus.post(filterMatch);
            assertEquals(1, filterStack[0]);

            filterStack[0] = 1;
            filterStack[1] = ItemID.BONES;
            eventBus.post(filterMatch);
            assertEquals(0, filterStack[0]);

            org.mockito.Mockito.clearInvocations(bankTitle);
            eventBus.post(new ScriptPostFired(ScriptID.BANKMAIN_FINISHBUILDING));
            verify(bankTitle).setText("Ironman Autopilot: " + CLOAK_TITLE);

            // Toggling native search (e.g. Ctrl+F) deactivates before CS2 rebuild runs.
            eventBus.post(new ScriptPreFired(ScriptID.BANKMAIN_SEARCH_TOGGLE));
            filterStack[0] = 1;
            filterStack[1] = ItemID.BONES;
            eventBus.post(filterMatch);
            assertEquals(1, filterStack[0]);

            // Reactivate, then verify shutdown with an open active bank hides widgets and re-lays out the bank.
            eventBus.post(toggleClick);
            clientThread.drain();
            org.mockito.Mockito.clearInvocations(bankSearch);
            stop();
            clientThread.drain();
            verify(tabBackground).setHidden(true);
            verify(tabIcon).setHidden(true);
            verify(bankSearch).layoutBank();
        } finally {
            eventBus.unregister(defaultPriorityPeer);
        }
    }

    @Test
    void bankTabLifecycle_logoutHopConfigAndPause_hideSyntheticWidgetsAndSuppressFiltering() {
        startAtCloakClaim();
        Widget bankUniverse = mock(Widget.class);
        Widget tabBackground = mock(Widget.class);
        Widget tabIcon = mock(Widget.class);
        when(bankUniverse.createChild(anyInt())).thenReturn(tabBackground, tabIcon);
        when(client.mockClient.getWidget(InterfaceID.Bankmain.UNIVERSE)).thenReturn(bankUniverse);

        WidgetLoaded bankLoaded = new WidgetLoaded();
        bankLoaded.setGroupId(InterfaceID.BANKMAIN);
        eventBus.post(bankLoaded);

        MenuOptionClicked toggleClick = mock(MenuOptionClicked.class);
        when(toggleClick.getWidget()).thenReturn(tabIcon);
        when(toggleClick.getMenuOption()).thenReturn(AutopilotBankTabController.ACTION_VIEW_TAB);

        ScriptCallbackEvent filterEvent = new ScriptCallbackEvent();
        filterEvent.setEventName(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK);

        // 1. Activate tab and verify non-matching items are filtered out.
        eventBus.post(toggleClick);
        clientThread.drain();
        int[] filterStack = new int[] {1, ItemID.BONES};
        when(client.mockClient.getIntStack()).thenReturn(filterStack);
        when(client.mockClient.getIntStackSize()).thenReturn(2);
        eventBus.post(filterEvent);
        assertEquals(0, filterStack[0]);

        // 2. Disabling showBankFilterTab hides widgets, re-lays out bank, and stops filtering.
        org.mockito.Mockito.clearInvocations(tabBackground, tabIcon, bankSearch);
        config.bankFilterTab = false;
        postConfig(CONFIG_GROUP, KEY_SHOW_BANK_FILTER_TAB);
        clientThread.drain();
        verify(tabBackground).setHidden(true);
        verify(tabIcon).setHidden(true);
        verify(bankSearch).layoutBank();
        filterStack[0] = 1;
        eventBus.post(filterEvent);
        assertEquals(1, filterStack[0]);

        // 3. Re-enable + re-activate, then Pause guidance -> hides widgets, re-lays out, stops filtering.
        config.bankFilterTab = true;
        postConfig(CONFIG_GROUP, KEY_SHOW_BANK_FILTER_TAB);
        clientThread.drain();
        eventBus.post(toggleClick);
        clientThread.drain();
        org.mockito.Mockito.clearInvocations(tabBackground, tabIcon, bankSearch);
        session().setGuidancePaused(true);
        clientThread.drain();
        verify(tabBackground).setHidden(true);
        verify(tabIcon).setHidden(true);
        verify(bankSearch).layoutBank();
        filterStack[0] = 1;
        eventBus.post(filterEvent);
        assertEquals(1, filterStack[0]);

        // 4. Unpause + re-activate, then LOGIN_SCREEN -> hides widgets, re-lays out, stops filtering.
        session().setGuidancePaused(false);
        clientThread.drain();
        eventBus.post(toggleClick);
        clientThread.drain();
        org.mockito.Mockito.clearInvocations(tabBackground, tabIcon, bankSearch);
        changeGameState(GameState.LOGIN_SCREEN);
        clientThread.drain();
        verify(tabBackground, org.mockito.Mockito.atLeastOnce()).setHidden(true);
        verify(tabIcon, org.mockito.Mockito.atLeastOnce()).setHidden(true);
        verify(bankSearch).layoutBank();
        filterStack[0] = 1;
        eventBus.post(filterEvent);
        assertEquals(1, filterStack[0]);

        // 5. Log back in, open bank + activate, then HOPPING -> hides widgets and re-lays out.
        when(client.mockClient.getIntStack()).thenAnswer(invocation -> new int[] {client.questsFinished ? 2 : client.questInProgress ? 0 : 1});
        when(bankUniverse.createChild(anyInt())).thenReturn(tabBackground, tabIcon);
        changeGameState(GameState.LOGGED_IN);
        tick();
        clientThread.drain();
        eventBus.post(bankLoaded);
        eventBus.post(toggleClick);
        clientThread.drain();
        org.mockito.Mockito.clearInvocations(tabBackground, tabIcon, bankSearch);
        changeGameState(GameState.HOPPING);
        clientThread.drain();
        verify(tabBackground, org.mockito.Mockito.atLeastOnce()).setHidden(true);
        verify(tabIcon, org.mockito.Mockito.atLeastOnce()).setHidden(true);
        verify(bankSearch).layoutBank();

        // 6. Verify remaining v3 config toggles suppress registered overlays cleanly.
        changeGameState(GameState.LOGGED_IN);
        tick();
        clientThread.drain();
        config.builtInPath = false;
        postConfig(CONFIG_GROUP, KEY_SHOW_BUILT_IN_PATH);
        config.minimapGuidance = false;
        postConfig(CONFIG_GROUP, KEY_SHOW_MINIMAP_GUIDANCE);
        config.widgetHighlights = false;
        postConfig(CONFIG_GROUP, KEY_SHOW_WIDGET_HIGHLIGHTS);
        clientThread.drain();
        MinimapGuidanceOverlay minimapOverlay = registered.stream()
            .filter(MinimapGuidanceOverlay.class::isInstance)
            .map(MinimapGuidanceOverlay.class::cast).findFirst().orElseThrow();
        ActionItemHighlightOverlay actionOverlay = registered.stream()
            .filter(ActionItemHighlightOverlay.class::isInstance)
            .map(ActionItemHighlightOverlay.class::cast).findFirst().orElseThrow();
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(minimapOverlay.render(graphics.graphics()));
            assertNull(actionOverlay.render(graphics.graphics()));
            assertTrue(graphics.outlines().isEmpty());
            assertTrue(graphics.fills().isEmpty());
        }
    }

    @Test
    void guidancePause_sidebarToggle_mutesAndRestoresVisualsWhileAccountSyncStaysLive() throws Exception {
        startAtCloakClaim();
        eventBus.post(new ItemContainerChanged(InventoryID.INV, itemContainer()));
        tick();
        AutopilotPanel panel = panel();
        NPC targetNpc = client.hintNpc;
        assertNotNull(targetNpc);
        assertEquals(CLOAK_DESTINATION, shortestPath.target);
        assertEquals(1, mapPins.size());
        assertEquals(List.of(client.hull), worldOutlines());
        assertBankHighlight(true);
        StepHudOverlay hud = (StepHudOverlay) registered.get(2);
        hud.setPreferredSize(new Dimension(280, 0));
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNotNull(hud.render(graphics.graphics()));
        }

        SwingUtilities.invokeAndWait(() -> button(panel, "Pause").doClick(0));
        assertFalse(session().isGuidancePaused());
        clientThread.drain();
        assertTrue(session().isGuidancePaused());
        assertNull(client.hintNpc);
        assertNull(client.hintPoint);
        assertTrue(mapPins.isEmpty());
        assertNull(shortestPath.target);
        assertTrue(worldOutlines().isEmpty());
        assertBankHighlight(false);
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(hud.render(graphics.graphics()));
            assertTrue(graphics.text().isEmpty());
        }

        client.realThievingLevel = 14;
        eventBus.post(new StatChanged(Skill.THIEVING, 1600, 9, 42));
        tick();
        postConfig(CONFIG_GROUP, KEY_SHOW_HINT_ARROW);
        postConfig(CONFIG_GROUP, KEY_SHOW_WORLD_MAP_PIN);
        eventBus.post(new PluginChanged(new ShortestPathPlugin(), true));
        eventBus.post(new NpcDespawned(targetNpc));
        eventBus.post(new NpcSpawned(targetNpc));
        clientThread.drain();
        assertEquals(14, session().getCurrentAccountState().getSkillLevel(Skill.THIEVING));
        assertNull(client.hintNpc);
        assertNull(client.hintPoint);
        assertTrue(mapPins.isEmpty());
        assertNull(shortestPath.target);
        assertEquals(List.of("path", "getTarget", "currentTarget", "clear"), shortestPath.messages);

        flushEdt();
        clickAndDrain(panel, "Resume");
        assertFalse(session().isGuidancePaused());
        assertSame(targetNpc, client.hintNpc);
        assertEquals(CLOAK_DESTINATION, mapPins.get(0).getWorldPoint());
        assertEquals(CLOAK_DESTINATION, shortestPath.target);
        assertEquals(List.of(client.hull), worldOutlines());
        assertBankHighlight(true);
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNotNull(hud.render(graphics.graphics()));
        }
    }

    @Test
    void guidancePause_restartWhilePaused_restoresDefaultGuidance() throws Exception {
        startAtCloakClaim();
        AutopilotPanel panel = panel();
        clickAndDrain(panel, "Pause");
        AutopilotSession stopped = session();
        assertTrue(stopped.isGuidancePaused());
        stop();
        clientThread.drain();
        assertFalse(stopped.isGuidancePaused());
        assertTrue(mapPins.isEmpty());
        assertNull(shortestPath.target);
        startAtCloakClaim();
        flushEdt();
        assertNotSame(stopped, session());
        assertFalse(session().isGuidancePaused());
        assertNotNull(client.hintNpc);
        assertEquals(CLOAK_DESTINATION, shortestPath.target);
        assertEquals(1, mapPins.size());
        SwingUtilities.invokeAndWait(() -> assertNotNull(button(latestPanel(), "Pause")));
        assertEquals(List.of(client.hull), worldOutlines());
    }

    private void assertBankHighlight(boolean visible) {
        BankItemOverlay bank = registered.stream().filter(BankItemOverlay.class::isInstance)
            .map(BankItemOverlay.class::cast).findFirst().orElseThrow();
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            bank.renderItemOverlay(graphics.graphics(), ItemID.COINS,
                new WidgetItem(ItemID.COINS, DIARY_COINS, new Rectangle(20, 30, 32, 28), null, null));
            assertEquals(visible ? List.of(new Rectangle(20, 30, 31, 27)) : List.of(), graphics.outlines());
            assertEquals(visible ? List.of("x500", "x500") : List.of(), graphics.text());
        }
    }

    @Test
    void onGameTick_foreignArrowClearedWhileStationary_restoresAutopilotArrow() {
        WorldPoint foreignPoint = new WorldPoint(3000, 3000, 0);
        client.hintPoint = foreignPoint;
        startAtCloakClaim();
        assertEquals(foreignPoint, client.hintPoint);
        assertNull(client.hintNpc);
        AutopilotSnapshot before = snapshot();

        client.hintPoint = null;
        tick();

        assertSame(before, snapshot());
        assertNotNull(client.hintNpc);
    }

    @Test
    void onNpcChanged_transformation_refreshesArrowWithoutNewSnapshot() {
        startAtCloakClaim();
        NPC target = client.hintNpc;
        AutopilotSnapshot before = snapshot();
        NPCComposition previous = mock(NPCComposition.class);
        when(previous.getId()).thenReturn(NpcID.ARDY_TWOPINTS_DIARY);
        when(target.getId()).thenReturn(NpcID.HANS);

        eventBus.post(new NpcChanged(target, previous));

        assertSame(before, snapshot());
        assertEquals(CLOAK_DESTINATION, client.hintPoint);
        assertNull(client.hintNpc);

        when(previous.getId()).thenReturn(NpcID.HANS);
        when(target.getId()).thenReturn(NpcID.ARDY_TWOPINTS_DIARY);
        eventBus.post(new NpcChanged(target, previous));

        assertSame(before, snapshot());
        assertSame(target, client.hintNpc);
    }

    @ParameterizedTest
    @EnumSource(ObjectEventType.class)
    void objectSceneEvents_matchingObject_refreshArrowWithoutNewSnapshot(ObjectEventType type) {
        TaskDefinition destination = task("object").steps(List.of(
            StepDefinition.builder(StepType.INTERACT_OBJECT, "Find the object")
                .worldPoint(new WorldLocation(CLOAK_DESTINATION.getX(), CLOAK_DESTINATION.getY(), 0))
                .objectIds(List.of(ObjectID.WELL)).build())).build();
        client.gameState = GameState.LOGGED_IN;
        start(GuideCatalog.of(List.of(destination), List.of(route(TEST_ROUTE_ID, destination.getId()))));
        clientThread.drain();
        AutopilotSnapshot before = snapshot();
        TileObject object = type.create();
        WorldView world = client.mockClient.getTopLevelWorldView();
        when(object.getWorldView()).thenReturn(world);
        when(object.getWorldLocation()).thenReturn(NPC_LOCATION);
        when(object.getId()).thenReturn(ObjectID.WELL);
        assertEquals(CLOAK_DESTINATION, client.hintPoint);

        eventBus.post(type.spawn(object));

        assertSame(before, snapshot());
        assertEquals(NPC_LOCATION, client.hintPoint);

        eventBus.post(type.despawn(object));

        assertSame(before, snapshot());
        assertEquals(CLOAK_DESTINATION, client.hintPoint);
    }

    private enum ObjectEventType {
        GAME, WALL, DECORATIVE, GROUND;

        TileObject create() {
            switch (this) {
                case GAME: return mock(GameObject.class);
                case WALL: return mock(WallObject.class);
                case DECORATIVE: return mock(DecorativeObject.class);
                case GROUND: return mock(GroundObject.class);
                default: throw new IllegalStateException(name());
            }
        }

        Object spawn(TileObject object) {
            switch (this) {
                case GAME:
                    GameObjectSpawned game = new GameObjectSpawned();
                    game.setGameObject((GameObject) object);
                    return game;
                case WALL:
                    WallObjectSpawned wall = new WallObjectSpawned();
                    wall.setWallObject((WallObject) object);
                    return wall;
                case DECORATIVE:
                    DecorativeObjectSpawned decorative = new DecorativeObjectSpawned();
                    decorative.setDecorativeObject((DecorativeObject) object);
                    return decorative;
                case GROUND:
                    GroundObjectSpawned ground = new GroundObjectSpawned();
                    ground.setGroundObject((GroundObject) object);
                    return ground;
                default: throw new IllegalStateException(name());
            }
        }

        Object despawn(TileObject object) {
            switch (this) {
                case GAME:
                    GameObjectDespawned game = new GameObjectDespawned();
                    game.setGameObject((GameObject) object);
                    return game;
                case WALL:
                    WallObjectDespawned wall = new WallObjectDespawned();
                    wall.setWallObject((WallObject) object);
                    return wall;
                case DECORATIVE:
                    DecorativeObjectDespawned decorative = new DecorativeObjectDespawned();
                    decorative.setDecorativeObject((DecorativeObject) object);
                    return decorative;
                case GROUND:
                    GroundObjectDespawned ground = new GroundObjectDespawned();
                    ground.setGroundObject((GroundObject) object);
                    return ground;
                default: throw new IllegalStateException(name());
            }
        }
    }

    @Test
    void guidancePause_foreignHintArrowAndPath_doesNotClearThem() {
        startAtCloakClaim();
        WorldPoint foreignPoint = new WorldPoint(3200, 3200, 1);
        client.hintNpc = null;
        client.hintPoint = foreignPoint;
        shortestPath.target = foreignPoint;

        session().setGuidancePaused(true);
        clientThread.drain();

        assertEquals(foreignPoint, client.hintPoint);
        assertEquals(foreignPoint, shortestPath.target);
        assertTrue(mapPins.isEmpty());
        verify(client.mockClient, never()).clearHintArrow();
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
    void startUp_savedLegacyRoute_loadsBundledRouteAndRendersFirstTask() throws Exception {
        config.routeId = "bruhsailer-ch1";
        client.gameState = GameState.LOGGED_IN;

        plugin.startUp();
        eventBus.register(plugin);
        clientThread.drain();

        assertEquals(Optional.of("bruhsailer"), session().getViewSnapshot().getActiveRouteId());
        assertEquals("quest_cooks_assistant", snapshot().getActiveTask().orElseThrow().getId());
        AutopilotPanel panel = panel();
        SwingUtilities.invokeAndWait(() -> assertTrue(hasLabel(panel, "Help the Lumbridge cook")));
    }

    @Test
    void onGameTick_suggestionsSelectedBeforeLogin_waitsForRealQuestState() throws Exception {
        start();
        clientThread.drain();
        AutopilotPanel panel = panel();
        SwingUtilities.invokeAndWait(panel::showSuggestionsTab);
        client.questsFinished = true;

        changeGameState(GameState.LOGGED_IN);

        assertFalse(session().getViewSnapshot().isAccountSynced());
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(hasLabel(panel, "Syncing account..."));
            assertFalse(hasLabel(panel, WATERFALL_TITLE));
            assertTrue(find(panel, AbstractButton.class, button -> "Start task".equals(button.getText())).isEmpty());
        });

        tick();

        assertTrue(session().getViewSnapshot().isAccountSynced());
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(hasLabel(panel, "Syncing"));
            assertFalse(hasLabel(panel, WATERFALL_TITLE));
            assertTrue(hasLabel(panel, CLOAK_TITLE));
            assertTrue(hasLabel(panel, FAIRY_TITLE));
            assertTrue(button(panel, "Start task").isEnabled());
        });
    }

    @Test
    void startUp_savedAlmostReadyDisabled_usesPreferenceForFirstSuggestionsRender() throws Exception {
        config.almostReady = false;

        startLoggedIn();

        AutopilotPanel panel = panel();
        SwingUtilities.invokeAndWait(() -> {
            panel.showSuggestionsTab();
            button(panel, "Filters (1)").doClick(0);
            assertFalse(button(panel, "Almost ready (1 away)").isSelected());
            assertTrue(hasLabel(panel, WATERFALL_TITLE));
            assertFalse(hasLabel(panel, FAIRY_TITLE));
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
    void selectRoute_sidebarCombo_persistsAndUpdatesSessionThroughConfigEvent() throws Exception {
        String initialRouteId = config.activeRouteId();
        String otherRouteId = "other-route";
        TaskDefinition initialTask = task("initial").build();
        TaskDefinition otherTask = task("other").build();
        GuideCatalog catalog = GuideCatalog.of(List.of(initialTask, otherTask), List.of(
            route(initialRouteId, initialTask.getId()), route(otherRouteId, otherTask.getId())));
        client.gameState = GameState.LOGGED_IN;
        start(catalog);
        clientThread.drain();
        AutopilotPanel panel = panel();
        AutopilotSnapshot initial = snapshot();
        assertEquals(initialRouteId, initial.getRoute().getId());

        SwingUtilities.invokeAndWait(() -> find(panel, JComboBox.class,
            combo -> "Active route".equals(combo.getAccessibleContext().getAccessibleName()))
            .orElseThrow().setSelectedIndex(1));

        clientThread.runNext();
        verify(configManager).setConfiguration(CONFIG_GROUP, KEY_ACTIVE_ROUTE_ID, otherRouteId);
        assertSame(initial, snapshot());
        clientThread.drain();
        assertEquals(otherRouteId, snapshot().getRoute().getId());
        assertEquals(otherTask.getId(), activeTaskId());
        SwingUtilities.invokeAndWait(() -> assertTrue(hasLabel(panel, otherTask.getTitle())));
    }

    @Test
    void clickStepControls_sidebarNextThenRewind_updatesSessionAndRenderedStep() throws Exception {
        startAtCloakWithdrawal();
        AutopilotPanel panel = panel();
        assertEquals(StepType.WITHDRAW_BANK, activeStepType());

        clickAndDrain(panel, "Next step");

        assertEquals(1, snapshot().getActiveStepIndex());
        assertEquals(StepType.NOTE, activeStepType());
        assertRenderedActiveStep(panel);

        clickRewind(panel);
        clientThread.drain();

        assertEquals(0, snapshot().getActiveStepIndex());
        assertEquals(StepType.WITHDRAW_BANK, activeStepType());
        assertRenderedActiveStep(panel);
    }

    @Test
    void clickNextStep_inventoryTickOvertakesQueuedClick_doesNotSkipTheNewStep() throws Exception {
        startAtCloakWithdrawal();
        AutopilotPanel panel = panel();
        assertEquals(StepType.WITHDRAW_BANK, activeStepType());
        SwingUtilities.invokeAndWait(() -> button(panel, "Next step").doClick(0));
        eventBus.post(new ItemContainerChanged(InventoryID.INV, itemContainer(new Item(ItemID.COINS, DIARY_COINS))));
        tick();
        SessionViewSnapshot advanced = session().getViewSnapshot();
        assertEquals(StepType.NOTE, activeStepType());

        clientThread.drain();

        assertSame(advanced, session().getViewSnapshot());
        assertEquals(1, snapshot().getActiveStepIndex());
        assertRenderedActiveStep(panel);
    }

    @Test
    void clickRewind_taskChangeOvertakesQueuedClick_doesNotRewindNewTask() throws Exception {
        startAtCloakWithdrawal();
        AutopilotPanel panel = panel();
        clickAndDrain(panel, "Next step");
        clientThread.invokeLater(() -> session().markTaskCompleted(CLOAK_TASK));
        clickRewind(panel);
        clientThread.runNext();
        assertEquals(FAIRY_TASK, activeTaskId());
        SessionViewSnapshot changed = session().getViewSnapshot();

        clientThread.drain();

        assertSame(changed, session().getViewSnapshot());
        assertEquals(FAIRY_TASK, activeTaskId());
        SwingUtilities.invokeAndWait(() -> assertTrue(hasLabel(panel, FAIRY_TITLE)));
    }

    @ParameterizedTest
    @CsvSource({"Complete,Completed", "Skip,Skipped"})
    void clickUndo_sidebarTaskOverride_restoresThePreviousRouteTask(String action, String banner) throws Exception {
        startLoggedIn();
        AutopilotPanel panel = panel();
        String initialTaskId = activeTaskId();
        Predicate<AccountState> overridden = "Complete".equals(action)
            ? state -> state.isManuallyCompleted(initialTaskId) : state -> state.isSkipped(initialTaskId);

        clickAndDrain(panel, action);

        assertTrue(overridden.test(session().getCurrentAccountState()));
        assertEquals(CLOAK_TASK, activeTaskId());
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(hasLabel(panel, CLOAK_TITLE));
            assertTrue(hasLabel(panel, banner + " " + WATERFALL_TITLE));
        });

        clickAndDrain(panel, "Undo");

        assertFalse(overridden.test(session().getCurrentAccountState()));
        assertEquals(initialTaskId, activeTaskId());
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(hasLabel(panel, WATERFALL_TITLE));
            assertFalse(hasLabel(panel, banner + " " + WATERFALL_TITLE));
        });
    }

    @ParameterizedTest
    @CsvSource({"true,Start task", "false,Pin task"})
    void clickReturn_focusedSidebarSuggestion_restoresTheRouteTask(boolean ready, String action) throws Exception {
        client.questsFinished = ready;
        startLoggedIn();
        AutopilotPanel panel = panel();
        String routeTask = activeTaskId();
        String routeTitle = snapshot().getActiveTask().orElseThrow().getTitle();

        SwingUtilities.invokeAndWait(() -> {
            panel.showSuggestionsTab();
            button(suggestionCard(panel, FAIRY_TITLE), action).doClick(0);
        });
        clientThread.drain();

        assertTrue(snapshot().isUsingFocusedTask());
        assertEquals(FAIRY_TASK, activeTaskId());
        SwingUtilities.invokeAndWait(() -> assertTrue(hasLabel(panel, "Pinned from Suggestions")));

        clickAndDrain(panel, "Return");

        assertFalse(snapshot().isUsingFocusedTask());
        assertEquals(routeTask, activeTaskId());
        SwingUtilities.invokeAndWait(() -> {
            assertFalse(hasLabel(panel, "Pinned from Suggestions"));
            assertTrue(hasLabel(panel, routeTitle));
        });
    }

    @Test
    void clickReset_sidebarSkippedStrip_clearsSessionOverridesAndHidesStrip() throws Exception {
        startLoggedIn();
        AutopilotPanel panel = panel();
        String initialTask = activeTaskId();
        clickAndDrain(panel, "Skip");
        SwingUtilities.invokeAndWait(() -> assertTrue(hasLabel(panel, "1 skipped")));

        clickAndDrain(panel, "Reset");

        assertFalse(session().getCurrentAccountState().isSkipped(initialTask));
        assertEquals(initialTask, activeTaskId());
        SwingUtilities.invokeAndWait(() -> assertFalse(hasLabel(panel, "1 skipped")));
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
        assertEquals(List.of(
                WorldStepOverlay.class,
                BankItemOverlay.class,
                StepHudOverlay.class,
                MinimapGuidanceOverlay.class,
                WorldMapLineOverlay.class,
                BankTabSummaryOverlay.class,
                ActionItemHighlightOverlay.class,
                SpellbookHighlightOverlay.class,
                DialogChoiceHighlightOverlay.class),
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
        session().advanceStep(CLOAK_TASK, snapshot().getActiveStepIndex());
        session().rewindStepCursor(CLOAK_TASK);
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
        start(lifecycleCatalog());
    }

    private void start(GuideCatalog catalog) {
        try (MockedStatic<GuideRepository> repository = mockStatic(GuideRepository.class)) {
            repository.when(() -> GuideRepository.loadFromClasspath(any(Gson.class))).thenReturn(catalog);
            plugin.startUp();
        }
        eventBus.register(plugin);
    }

    private static GuideCatalog lifecycleCatalog() {
        TaskDefinition waterfall = TaskDefinition.builder("quest_waterfall", WATERFALL_TITLE, TaskCategory.QUEST)
            .completion(new QuestRequirement(Quest.WATERFALL_QUEST, QuestState.FINISHED))
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Follow Waterfall Quest")
                .quest(Quest.WATERFALL_QUEST).build()))
            .build();
        ItemRequirement coins = new ItemRequirement(ItemID.COINS, DIARY_COINS, "Coins");
        VarbitRequirement diaryReward = new VarbitRequirement(VarbitID.ARDOUGNE_EASY_REWARD, 1);
        TaskDefinition cloak = TaskDefinition.builder(CLOAK_TASK, CLOAK_TITLE, TaskCategory.UNLOCK)
            .prerequisites(new AllOfRequirement(List.of(
                new QuestRequirement(Quest.BIOHAZARD, QuestState.FINISHED),
                new QuestRequirement(Quest.RUNE_MYSTERIES, QuestState.FINISHED),
                new SkillRequirement(Skill.THIEVING, 5))))
            .completion(diaryReward)
            .recommendedItems(List.of(coins))
            .steps(List.of(
                StepDefinition.builder(StepType.WITHDRAW_BANK, "Bring coins").items(List.of(coins)).build(),
                StepDefinition.builder(StepType.NOTE, "Finish the diary tasks")
                    .completion(new VarbitRequirement(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, 1)).build(),
                StepDefinition.builder(StepType.TALK_TO_NPC, "Claim the cloak")
                    .npcIds(List.of(NpcID.ARDY_TWOPINTS_DIARY))
                    .worldPoint(new WorldLocation(
                        CLOAK_DESTINATION.getX(), CLOAK_DESTINATION.getY(), CLOAK_DESTINATION.getPlane()))
                    .build()))
            .build();
        TaskDefinition fairyRings = TaskDefinition.builder(FAIRY_TASK, FAIRY_TITLE, TaskCategory.UNLOCK)
            .prerequisites(new QuestRequirement(Quest.FAIRYTALE_I__GROWING_PAINS, QuestState.FINISHED))
            .completion(new VarbitRequirement(VarbitID.FAIRY2_QUEENCURE_QUEST, FAIRY_RING_UNLOCK_PROGRESS))
            .steps(List.of(StepDefinition.builder(StepType.NOTE, "Ask the Fairy Godfather for access").build()))
            .build();

        return GuideCatalog.of(List.of(waterfall, cloak, fairyRings),
            List.of(route(TEST_ROUTE_ID, waterfall.getId(), cloak.getId(), fairyRings.getId())));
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

    @Test
    void shortestPathResult_travelPhase_rendersRouteSummary() {
        Player player = mock(Player.class);
        when(player.getWorldLocation()).thenReturn(new WorldPoint(3200, 3200, 0));
        when(client.mockClient.getLocalPlayer()).thenReturn(player);
        WorldView world = client.mockClient.getTopLevelWorldView();
        when(world.getBaseX()).thenReturn(3190);
        when(world.getBaseY()).thenReturn(3190);
        startAtCloakClaim();
        tick();
        clientThread.drain();
        StepHudOverlay hud = (StepHudOverlay) registered.get(2);
        hud.setPreferredSize(new Dimension(280, 0));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNotNull(hud.render(graphics.graphics()));
            assertTrue(graphics.text().contains("Route: Boat -> Gate"));
        }
        assertFalse(shortestPath.routeQueries.isEmpty());
    }

    private void startAtCloakClaim() {
        prepareCloakClaim();
        start();
        clientThread.drain();
    }

    private void startAtCloakWithdrawal() {
        client.questsFinished = true;
        startLoggedIn();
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

    private void postConfigChange(String key, String previous, String value) {
        if (Objects.equals(previous, value)) {
            return;
        }
        ConfigChanged event = new ConfigChanged();
        event.setGroup(CONFIG_GROUP);
        event.setKey(key);
        event.setOldValue(previous);
        event.setNewValue(value);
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

    private AutopilotPanel latestPanel() {
        ArgumentCaptor<NavigationButton> capture = ArgumentCaptor.forClass(NavigationButton.class);
        verify(toolbar, org.mockito.Mockito.times(2)).addNavigation(capture.capture());
        return (AutopilotPanel) capture.getValue().getPanel();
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

    private String activeTaskId() {
        return snapshot().getActiveTask().orElseThrow().getId();
    }

    private void clickAndDrain(AutopilotPanel panel, String action) throws Exception {
        SwingUtilities.invokeAndWait(() -> button(panel, action).doClick(0));
        clientThread.drain();
    }

    private static void clickRewind(AutopilotPanel panel) throws Exception {
        SwingUtilities.invokeAndWait(() -> find(panel, AbstractButton.class,
            button -> "Rewind steps".equals(button.getAccessibleContext().getAccessibleName()))
            .orElseThrow().doClick(0));
    }

    private void assertRenderedActiveStep(AutopilotPanel panel) throws Exception {
        String description = snapshot().getActiveStep().orElseThrow().getDescription();
        SwingUtilities.invokeAndWait(() -> assertTrue(find(panel, JLabel.class, label ->
            OSRS_YELLOW.equals(label.getForeground()) && label.getText().contains(description)).isPresent()));
    }

    private List<Shape> worldOutlines() {
        outlinedShapes.clear();
        WorldStepOverlay worldOverlay = registered.stream()
            .filter(WorldStepOverlay.class::isInstance)
            .map(WorldStepOverlay.class::cast)
            .reduce((first, second) -> second)
            .orElseThrow();
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            worldOverlay.render(graphics.graphics());
            List<Shape> combined = new ArrayList<>(outlinedShapes);
            combined.addAll(graphics.outlines());
            return combined;
        }
    }

    @PluginDescriptor(name = "Shortest Path")
    private static final class ShortestPathPlugin extends Plugin {
    }

    private static final class MutableConfig implements IronmanAutopilotConfig {
        private String routeId = IronmanAutopilotConfig.super.activeRouteId();
        private boolean shortestPathEnabled = true;
        private boolean almostReady = DEFAULT_INCLUDE_ALMOST_READY;
        private boolean hintArrow = true;
        private boolean worldMapPin = true;
        private boolean builtInPath = true;
        private boolean minimapGuidance = true;
        private boolean bankFilterTab = true;
        private boolean widgetHighlights = true;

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

        @Override
        public boolean showHintArrow() {
            return hintArrow;
        }

        @Override
        public boolean showWorldMapPin() {
            return worldMapPin;
        }

        @Override
        public boolean showBuiltInPath() {
            return builtInPath;
        }

        @Override
        public boolean showMinimapGuidance() {
            return minimapGuidance;
        }

        @Override
        public boolean showBankFilterTab() {
            return bankFilterTab;
        }

        @Override
        public boolean showWidgetHighlights() {
            return widgetHighlights;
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
        private final List<PluginMessage> routeQueries = new ArrayList<>();
        private WorldPoint target;

        private ShortestPathPeer(EventBus eventBus, ClientThread clientThread) {
            eventBus.register(PluginMessage.class, message -> {
                if (!SHORTEST_PATH.equals(message.getNamespace())) {
                    return;
                }

                if ("query".equals(message.getName())) {
                    routeQueries.add(message);
                    clientThread.invokeLater(() -> eventBus.post(new PluginMessage(
                        SHORTEST_PATH, "result", Map.of("id", message.getData().get("id"),
                            "transports", List.of(Map.of("displayInfo", "Boat"), Map.of("displayInfo", "Gate"))))));
                    return;
                }
                if ("result".equals(message.getName())) {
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
        private boolean questInProgress;
        private boolean diaryComplete;
        private NPC hintNpc;
        private WorldPoint hintPoint;
        private final Shape hull = new Rectangle(20, 20, 24, 36);
        private final Client mockClient = mock(Client.class);

        private LifecycleClient() {
            WorldView world = worldWithTwoPints();
            when(mockClient.getTopLevelWorldView()).thenReturn(world);
            when(mockClient.getGameState()).thenAnswer(invocation -> gameState);
            when(mockClient.getRealSkillLevel(any(Skill.class)))
                .thenAnswer(invocation -> invocation.getArgument(0) == Skill.THIEVING ? realThievingLevel : 1);
            when(mockClient.getIntStack()).thenAnswer(invocation -> new int[] {questsFinished ? 2 : questInProgress ? 0 : 1});
            when(mockClient.hasHintArrow()).thenAnswer(invocation -> hintNpc != null || hintPoint != null);
            when(mockClient.getHintArrowNpc()).thenAnswer(invocation -> hintNpc);
            when(mockClient.getHintArrowPoint()).thenAnswer(invocation -> hintPoint);
            doAnswer(invocation -> {
                hintNpc = invocation.getArgument(0);
                hintPoint = null;
                return null;
            }).when(mockClient).setHintArrow(any(NPC.class));
            doAnswer(invocation -> {
                hintPoint = invocation.getArgument(0);
                hintNpc = null;
                return null;
            }).when(mockClient).setHintArrow(any(WorldPoint.class));
            doAnswer(invocation -> {
                hintNpc = null;
                hintPoint = null;
                return null;
            }).when(mockClient).clearHintArrow();
            when(mockClient.getVarbitValue(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE))
                .thenAnswer(invocation -> diaryComplete ? 1 : 0);
            when(mockClient.getItemContainer(InventoryID.INV)).thenAnswer(invocation -> inventory);
        }

        private WorldView worldWithTwoPints() {
            WorldView world = mock(WorldView.class);
            when(world.getBaseX()).thenReturn(CLOAK_DESTINATION.getX() - 10);
            when(world.getBaseY()).thenReturn(CLOAK_DESTINATION.getY() - 10);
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
