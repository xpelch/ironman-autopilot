package com.ironmanautopilot;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Provides;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.overlay.BankItemOverlay;
import com.ironmanautopilot.overlay.HintArrowController;
import com.ironmanautopilot.overlay.LoadedSceneGuidance;
import com.ironmanautopilot.overlay.SceneTargetTracker;
import com.ironmanautopilot.overlay.ShortestPathBridge;
import com.ironmanautopilot.overlay.StepHudOverlay;
import com.ironmanautopilot.overlay.WorldMapPinController;
import com.ironmanautopilot.overlay.WorldStepOverlay;
import com.ironmanautopilot.overlay.bank.AutopilotBankTabController;
import com.ironmanautopilot.overlay.bank.BankTabSummaryOverlay;
import com.ironmanautopilot.overlay.highlight.ActionItemHighlightOverlay;
import com.ironmanautopilot.overlay.highlight.DialogChoiceHighlightOverlay;
import com.ironmanautopilot.overlay.highlight.SpellbookHighlightOverlay;
import com.ironmanautopilot.overlay.navigation.GuidanceMarkerIcons;
import com.ironmanautopilot.overlay.navigation.MinimapGuidanceOverlay;
import com.ironmanautopilot.overlay.navigation.ScenePathfinder;
import com.ironmanautopilot.overlay.navigation.WorldMapLineOverlay;
import com.ironmanautopilot.state.AccountStateTracker;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.BankCacheStore;
import com.ironmanautopilot.state.ConfigManagerProfileStorage;
import com.ironmanautopilot.state.RuneLiteClientStateReader;
import com.ironmanautopilot.state.SessionViewSnapshot;
import com.ironmanautopilot.state.TaskOverrideStore;
import com.ironmanautopilot.ui.AutopilotPanel;
import com.ironmanautopilot.ui.AutopilotPanelActions;
import com.ironmanautopilot.ui.RuneLiteUiSpriteProvider;
import com.ironmanautopilot.ui.UiSpriteProvider;

import lombok.extern.slf4j.Slf4j;

import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.DecorativeObjectDespawned;
import net.runelite.api.events.DecorativeObjectSpawned;
import net.runelite.api.events.GameObjectDespawned;
import net.runelite.api.events.GameObjectSpawned;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GroundObjectDespawned;
import net.runelite.api.events.GroundObjectSpawned;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WallObjectDespawned;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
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
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.LinkBrowser;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;

@Slf4j
@PluginDescriptor(
        name = "Ironman Autopilot",
        description = "Guided Ironman route progression and live account-state task suggestions",
        tags = {"ironman", "guide", "progression"})
public final class IronmanAutopilotPlugin extends Plugin {
    private static final String SHORTEST_PATH_PLUGIN_NAME = "Shortest Path";

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ClientToolbar clientToolbar;
    @Inject private ItemManager itemManager;
    @Inject private SkillIconManager skillIconManager;
    @Inject private SpriteManager spriteManager;
    @Inject private OverlayManager overlayManager;
    @Inject private ModelOutlineRenderer modelOutlineRenderer;
    @Inject private BankSearch bankSearch;
    @Inject private WorldMapPointManager worldMapPointManager;
    @Inject private ConfigManager configManager;
    @Inject private EventBus eventBus;
    @Inject private Gson gson;
    @Inject private IronmanAutopilotConfig config;

    private volatile ActiveRuntime runtime;
    private List<Overlay> overlays = List.of();

    @Override
    protected void startUp() {
        ActiveRuntime started = createRuntime();
        AutopilotSession session = started.session;

        overlays =
                List.of(
                        new WorldStepOverlay(
                                client,
                                config,
                                session,
                                started.targets,
                                modelOutlineRenderer,
                                started.pathfinder),
                        new BankItemOverlay(session),
                        new StepHudOverlay(client, config, session, started.shortestPathBridge::getTransportInstructions),
                        new MinimapGuidanceOverlay(client, config, session, started.pathfinder, spriteManager),
                        new WorldMapLineOverlay(client, config, session, started.pathfinder),
                        new BankTabSummaryOverlay(client, started.bankTabController),
                        new ActionItemHighlightOverlay(client, config, session),
                        new SpellbookHighlightOverlay(client, config, session),
                        new DialogChoiceHighlightOverlay(client, config, session));
        runtime = started;
        session.addListener(started.guidanceListener);
        overlays.forEach(overlayManager::add);
        startSidebar(started);

        clientThread.invokeLater(
                () -> {
                    if (runtime != started) {
                        return;
                    }

                    started.loadWorldMapHelmIcon();
                    session.configure(config.activeRouteId(), config.enableShortestPathInterop());
                    if (client.getGameState() == GameState.LOGGED_IN) {
                        session.onLoggedIn();
                        started.targets.seed(client.getTopLevelWorldView());
                        session.onGameTick();
                    }
                });

        log.debug("Ironman Autopilot started");
    }

    @Override
    protected void shutDown() {
        ActiveRuntime stopped = runtime;
        runtime = null;
        overlays.forEach(overlayManager::remove);
        overlays = List.of();

        if (stopped != null) {
            stopped.session.removeListener(stopped.panelListener);
            stopped.session.removeListener(stopped.guidanceListener);
            SwingUtilities.invokeLater(() -> removeSidebar(stopped));
            clientThread.invoke(
                    () -> {
                        stopped.shortestPathBridge.clearRouteInstructions();
                        stopped.targets.clear();
                        stopped.pathfinder.clear();
                        stopped.hintArrow.clear();
                        stopped.worldMapPin.clear();
                        stopped.bankTabController.shutDown();
                        stopped.session.shutDown();
                    });
        }

        log.debug("Ironman Autopilot stopped");
    }

    @Provides
    IronmanAutopilotConfig provideConfig(ConfigManager configManager) {
        return configManager.getConfig(IronmanAutopilotConfig.class);
    }

    public Optional<AutopilotSession> getSession() {
        return Optional.ofNullable(runtime).map(active -> active.session);
    }

    public Optional<GuideCatalog> getCatalog() {
        return Optional.ofNullable(runtime).map(active -> active.catalog);
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event) {
        ActiveRuntime active = runtime;

        if (active == null) {
            return;
        }

        switch (event.getGameState()) {
            case LOGGED_IN:
                active.session.onLoggedIn();
                active.targets.onRegionLoaded(client.getTopLevelWorldView());
                active.syncHintArrow();
                break;
            case LOADING:
                active.shortestPathBridge.clearRouteInstructions();
                active.targets.onRegionLoading();
                active.pathfinder.clear();
                active.hintArrow.clear();
                break;
            case LOGIN_SCREEN:
            case HOPPING:
                active.shortestPathBridge.clearRouteInstructions();
                active.targets.clear();
                active.pathfinder.clear();
                active.session.onLoggedOut();
                active.hintArrow.clear();
                active.worldMapPin.clear();
                active.bankTabController.shutDown();
                break;
            default:
                break;
        }
    }

    @Subscribe
    public void onGameTick(GameTick event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.session.onGameTick();
            active.syncRouteQuery();
            active.syncHintArrow();
            active.bankTabController.onGameTick();
        }
    }

    @Subscribe
    public void onPluginMessage(PluginMessage event) {
        ActiveRuntime active = runtime;
        if (active != null) {
            active.shortestPathBridge.onPluginMessage(event);
        }
    }

    @Subscribe
    public void onStatChanged(StatChanged event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.tracker.onStatChanged(
                    event.getSkill(), client.getRealSkillLevel(event.getSkill()), event.getXp());
        }
    }

    @Subscribe
    public void onVarbitChanged(VarbitChanged event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.tracker.onVarbitChanged(
                    event.getVarbitId(), event.getVarpId(), event.getValue());
        }
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event) {
        ActiveRuntime active = runtime;

        if (active != null && event.getItemContainer() != null) {
            active.tracker.onItemContainerChanged(
                    event.getContainerId(),
                    () -> RuneLiteClientStateReader.aggregateItems(event.getItemContainer().getItems()));
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event) {
        ActiveRuntime active = runtime;

        if (active == null || !IronmanAutopilotConfig.CONFIG_GROUP.equals(event.getGroup())) {
            return;
        }

        switch (event.getKey()) {
            case IronmanAutopilotConfig.KEY_INCLUDE_ALMOST_READY:
                withSidebar(active, panel -> panel.setIncludeAlmostReady(config.includeAlmostReadySuggestions()));
                break;
            case IronmanAutopilotConfig.KEY_ACTIVE_ROUTE_ID:
            case IronmanAutopilotConfig.KEY_ENABLE_SHORTEST_PATH:
                dispatch(active, session -> session.configure(config.activeRouteId(), config.enableShortestPathInterop()));
                break;
            case IronmanAutopilotConfig.KEY_SHOW_HINT_ARROW:
                dispatch(active, session -> active.syncHintArrow());
                break;
            case IronmanAutopilotConfig.KEY_SHOW_WORLD_MAP_PIN:
                dispatch(active, session -> active.syncWorldMapPin());
                break;
            case IronmanAutopilotConfig.KEY_SHOW_BANK_FILTER_TAB:
                dispatch(active, session -> active.bankTabController.onStateChanged());
                break;
            case IronmanAutopilotConfig.KEY_SHOW_BUILT_IN_PATH:
                if (!config.showBuiltInPath()) {
                    dispatch(active, session -> active.pathfinder.clear());
                }
                break;
            default:
                break;
        }
    }

    @Subscribe
    public void onPluginChanged(PluginChanged event) {
        ActiveRuntime active = runtime;
        if (active == null || !SHORTEST_PATH_PLUGIN_NAME.equals(event.getPlugin().getName())) {
            return;
        }

        clientThread.invoke(
                () -> {
                    if (runtime != active) {
                        return;
                    }

                    if (event.isLoaded()) {
                        active.session.onTargetConsumerAvailable();
                    } else {
                        active.session.onTargetConsumerUnavailable();
                    }
                });
    }

    @Subscribe
    public void onNpcSpawned(NpcSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onNpcSpawned(event.getNpc())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onNpcDespawned(NpcDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onNpcDespawned(event.getNpc())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onNpcChanged(NpcChanged event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onNpcChanged(event.getNpc(), event.getOld().getId())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onGameObjectSpawned(GameObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectSpawned(event.getGameObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onGameObjectDespawned(GameObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectDespawned(event.getGameObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onWallObjectSpawned(WallObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectSpawned(event.getWallObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onWallObjectDespawned(WallObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectDespawned(event.getWallObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onDecorativeObjectSpawned(DecorativeObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectSpawned(event.getDecorativeObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onDecorativeObjectDespawned(DecorativeObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectDespawned(event.getDecorativeObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onGroundObjectSpawned(GroundObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectSpawned(event.getGroundObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onGroundObjectDespawned(GroundObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null && active.targets.onTileObjectDespawned(event.getGroundObject())) {
            active.syncHintArrow();
        }
    }

    @Subscribe
    public void onWidgetLoaded(WidgetLoaded event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.bankTabController.onWidgetLoaded(event);
        }
    }

    @Subscribe
    public void onWidgetClosed(WidgetClosed event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.bankTabController.onWidgetClosed(event);
        }
    }

    @Subscribe
    public void onMenuOptionClicked(MenuOptionClicked event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.bankTabController.onMenuOptionClicked(event);
        }
    }

    // Run after built-in BankTagsPlugin (default priority 0) so our active filter tab wins getSearchingTagTab/bankSearchFilter.
    @Subscribe(priority = -1)
    public void onScriptCallbackEvent(ScriptCallbackEvent event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.bankTabController.onScriptCallbackEvent(event);
        }
    }

    @Subscribe
    public void onScriptPreFired(ScriptPreFired event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.bankTabController.onScriptPreFired(event);
        }
    }

    @Subscribe
    public void onScriptPostFired(ScriptPostFired event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.bankTabController.onScriptPostFired(event);
        }
    }

    private void startSidebar(ActiveRuntime active) {
        UiSpriteProvider sprites = active.sprites;
        SuggestionEngine engine = new SuggestionEngine(active.catalog, new RequirementEvaluator(active.catalog));
        SessionViewSnapshot initial = active.session.getViewSnapshot();

        SwingUtilities.invokeLater(() -> {
            if (runtime != active) {
                return;
            }

            AutopilotPanel panel = new AutopilotPanel(
                active.catalog,
                engine,
                new AutopilotPanel.Controls(sprites, new PanelActions(active)));
            panel.setIncludeAlmostReady(config.includeAlmostReadySuggestions());
            panel.updateState(initial);

            if (runtime == active) {
                active.panel = panel;
                active.navigationButton = NavigationButton.builder()
                    .tooltip("Ironman Autopilot")
                    .icon(sprites.getPluginIcon())
                    .priority(5)
                    .panel(panel)
                    .build();
                clientToolbar.addNavigation(active.navigationButton);
            }
        });
        active.session.addListener(active.panelListener);
    }

    private void removeSidebar(ActiveRuntime stopped) {
        if (stopped.navigationButton != null) {
            clientToolbar.removeNavigation(stopped.navigationButton);
            stopped.navigationButton = null;
            stopped.panel = null;
        }
    }

    private void withSidebar(ActiveRuntime active, Consumer<AutopilotPanel> update) {
        if (runtime == active) {
            SwingUtilities.invokeLater(() -> {
                if (runtime == active && active.panel != null) {
                    update.accept(active.panel);
                }
            });
        }
    }

    private void dispatch(ActiveRuntime active, Consumer<AutopilotSession> mutation) {
        if (runtime == active) {
            clientThread.invokeLater(() -> {
                if (runtime == active) {
                    mutation.accept(active.session);
                }
            });
        }
    }

    private ActiveRuntime createRuntime() {
        GuideCatalog catalog = GuideRepository.loadFromClasspath(gson);
        ConfigManagerProfileStorage profileStorage = new ConfigManagerProfileStorage(configManager);
        AccountStateTracker.ProfileDependencies profile =
                new AccountStateTracker.ProfileDependencies(
                        new BankCacheStore(profileStorage, gson),
                        new TaskOverrideStore(profileStorage, gson),
                        Clock.systemUTC());
        AccountStateTracker tracker =
                new AccountStateTracker(catalog, new RuneLiteClientStateReader(client), profile);
        ShortestPathBridge shortestPathBridge = new ShortestPathBridge(eventBus, clientThread);
        AutopilotSession session =
                new AutopilotSession(
                        catalog,
                        new AutopilotEngine(catalog, new RequirementEvaluator(catalog)),
                        new AutopilotSession.RuntimeCollaborators(
                                tracker, shortestPathBridge));

        return new ActiveRuntime(catalog, tracker, session, shortestPathBridge);
    }

    private final class PanelActions implements AutopilotPanelActions {
        private final ActiveRuntime active;

        private PanelActions(ActiveRuntime active) {
            this.active = active;
        }

        @Override
        public void openWiki(String wikiUrl) {
            LinkBrowser.browse(wikiUrl);
        }

        @Override
        public void selectRoute(String routeId) {
            dispatch(active, session -> configManager.setConfiguration(
                IronmanAutopilotConfig.CONFIG_GROUP,
                IronmanAutopilotConfig.KEY_ACTIVE_ROUTE_ID,
                routeId));
        }

        @Override
        public void advanceStep(String taskId, int expectedStepIndex) {
            dispatch(active, session -> session.advanceStep(taskId, expectedStepIndex));
        }

        @Override
        public void rewindSteps(String taskId) {
            dispatch(active, session -> session.rewindStepCursor(taskId));
        }

        @Override
        public void completeTask(String taskId) {
            dispatch(active, session -> session.markTaskCompleted(taskId));
        }

        @Override
        public void unmarkTaskCompleted(String taskId) {
            dispatch(active, session -> session.unmarkTaskCompleted(taskId));
        }

        @Override
        public void skipTask(String taskId) {
            dispatch(active, session -> session.skipTask(taskId));
        }

        @Override
        public void unskipTask(String taskId) {
            dispatch(active, session -> session.unskipTask(taskId));
        }

        @Override
        public void resetSkippedTasks() {
            dispatch(active, AutopilotSession::resetSkippedTasks);
        }

        @Override
        public void focusTask(String taskId) {
            dispatch(active, session -> session.focusTask(taskId));
        }

        @Override
        public void clearFocusedTask() {
            dispatch(active, AutopilotSession::clearFocusedTask);
        }

        @Override
        public void setGuidancePaused(boolean paused) {
            dispatch(active, session -> session.setGuidancePaused(paused));
        }

        @Override
        public void setIncludeAlmostReady(boolean includeAlmostReady) {
            dispatch(active, session -> configManager.setConfiguration(
                IronmanAutopilotConfig.CONFIG_GROUP,
                IronmanAutopilotConfig.KEY_INCLUDE_ALMOST_READY,
                includeAlmostReady));
        }
    }

    private final class ActiveRuntime {
        private final GuideCatalog catalog;
        private final AccountStateTracker tracker;
        private final AutopilotSession session;
        private final ShortestPathBridge shortestPathBridge;
        private final SceneTargetTracker targets;
        private final ScenePathfinder pathfinder;
        private final UiSpriteProvider sprites;
        private final HintArrowController hintArrow;
        private final WorldMapPinController worldMapPin;
        private final AutopilotBankTabController bankTabController;
        private final Consumer<SessionViewSnapshot> guidanceListener;
        private final Consumer<SessionViewSnapshot> panelListener =
            snapshot -> withSidebar(this, panel -> panel.updateState(snapshot));
        // Navigation and panel references are owned by the Swing EDT.
        private AutopilotPanel panel;
        private NavigationButton navigationButton;

        private ActiveRuntime(
                GuideCatalog catalog, AccountStateTracker tracker, AutopilotSession session,
                ShortestPathBridge shortestPathBridge) {
            this.catalog = catalog;
            this.tracker = tracker;
            this.session = session;
            this.shortestPathBridge = shortestPathBridge;
            targets = new SceneTargetTracker(catalog);
            pathfinder = new ScenePathfinder();
            sprites = new RuneLiteUiSpriteProvider(itemManager, skillIconManager, spriteManager);
            hintArrow = new HintArrowController(client, targets);
            worldMapPin =
                    new WorldMapPinController(
                            worldMapPointManager,
                            GuidanceMarkerIcons.createWorldMapPinIcon(),
                            GuidanceMarkerIcons.createTargetStarIcon());
            bankTabController =
                    new AutopilotBankTabController(
                            client, clientThread, itemManager, bankSearch, config, session);
            guidanceListener = snapshot -> {
                syncRouteQuery();
                syncHintArrow();
                syncWorldMapPin();
                bankTabController.onStateChanged();
            };
        }

        private void syncRouteQuery() {
            SessionViewSnapshot view = session.getViewSnapshot();
            boolean enabled = config.enableShortestPathInterop() && !session.isGuidancePaused()
                && client.getGameState() == GameState.LOGGED_IN
                && LoadedSceneGuidance.resolvePhase(client, view) == GuidancePhase.TRAVEL;
            shortestPathBridge.syncRouteQuery(
                view.getAccountState().getPlayerLocation().orElse(null),
                view.getAutopilotSnapshot().flatMap(AutopilotSnapshot::getNavigationTarget).orElse(null),
                enabled);
        }

        private void syncHintArrow() {
            hintArrow.sync(session.getViewSnapshot(), config.showHintArrow() && !session.isGuidancePaused());
        }

        private void syncWorldMapPin() {
            worldMapPin.sync(session.getViewSnapshot(), config.showWorldMapPin() && !session.isGuidancePaused());
        }

        private void loadWorldMapHelmIcon() {
            AsyncBufferedImage ironmanHelm = itemManager.getImage(ItemID.IRONMAN_HELM);
            if (ironmanHelm == null) {
                return;
            }
            ironmanHelm.onLoaded(
                    () ->
                            clientThread.invokeLater(
                                    () -> {
                                        if (runtime == this) {
                                            worldMapPin.updateIcons(
                                                    GuidanceMarkerIcons.createWorldMapPinIcon(ironmanHelm),
                                                    ironmanHelm);
                                        }
                                    }));
        }
    }
}
