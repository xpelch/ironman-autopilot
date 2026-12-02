package com.ironmanautopilot;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Provides;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.overlay.BankItemOverlay;
import com.ironmanautopilot.overlay.SceneTargetTracker;
import com.ironmanautopilot.overlay.ShortestPathBridge;
import com.ironmanautopilot.overlay.StepHudOverlay;
import com.ironmanautopilot.overlay.WorldStepOverlay;
import com.ironmanautopilot.state.AccountStateTracker;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.BankCacheStore;
import com.ironmanautopilot.state.ConfigManagerProfileStorage;
import com.ironmanautopilot.state.ProfileStorage;
import com.ironmanautopilot.state.RuneLiteClientStateReader;
import com.ironmanautopilot.state.TaskOverrideStore;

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
import net.runelite.api.events.NpcChanged;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.NpcSpawned;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WallObjectDespawned;
import net.runelite.api.events.WallObjectSpawned;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

@Slf4j
@PluginDescriptor(
        name = "Ironman Autopilot",
        description = "Guided Ironman route progression and live account-state task suggestions",
        tags = {"ironman", "guide", "progression"})
public final class IronmanAutopilotPlugin extends Plugin {
    private static final String SHORTEST_PATH_PLUGIN_NAME = "Shortest Path";

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private RuneLiteServices services;
    @Inject private EventBus eventBus;
    @Inject private Gson gson;
    @Inject private IronmanAutopilotConfig config;

    private volatile ActiveRuntime runtime;
    private List<Overlay> overlays = List.of();

    @Override
    protected void startUp() {
        ActiveRuntime started = createRuntime();
        AutopilotSession session = started.session;
        session.configure(config.activeRouteId(), config.enableShortestPathInterop());

        overlays =
                List.of(
                        new WorldStepOverlay(client, session, started.targets),
                        new BankItemOverlay(session),
                        new StepHudOverlay(config, session));
        runtime = started;
        overlays.forEach(services.addOverlay);

        clientThread.invokeLater(
                () -> {
                    if (runtime == started && client.getGameState() == GameState.LOGGED_IN) {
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
        overlays.forEach(services.removeOverlay);
        overlays = List.of();

        if (stopped != null) {
            clientThread.invoke(
                    () -> {
                        stopped.targets.clear();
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
                break;
            case LOADING:
                active.targets.onRegionLoading();
                break;
            case LOGIN_SCREEN:
            case HOPPING:
                active.targets.clear();
                active.session.onLoggedOut();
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

        if (active != null && active.tracker.isSessionActive()
                && AccountStateTracker.isTrackedContainer(event.getContainerId())
                && event.getItemContainer() != null) {
            active.tracker.onItemContainerChanged(
                    event.getContainerId(),
                    RuneLiteClientStateReader.aggregateItems(event.getItemContainer().getItems()));
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event) {
        ActiveRuntime active = runtime;

        if (active == null || !IronmanAutopilotConfig.CONFIG_GROUP.equals(event.getGroup())
                || (!IronmanAutopilotConfig.KEY_ACTIVE_ROUTE_ID.equals(event.getKey())
                    && !IronmanAutopilotConfig.KEY_ENABLE_SHORTEST_PATH.equals(event.getKey()))) {
            return;
        }

        clientThread.invokeLater(
                () -> {
                    if (runtime == active) {
                        active.session.configure(
                                config.activeRouteId(), config.enableShortestPathInterop());
                    }
                });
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

        if (active != null) {
            active.targets.onNpcSpawned(event.getNpc());
        }
    }

    @Subscribe
    public void onNpcDespawned(NpcDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onNpcDespawned(event.getNpc());
        }
    }

    @Subscribe
    public void onNpcChanged(NpcChanged event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onNpcChanged(event.getNpc(), event.getOld().getId());
        }
    }

    @Subscribe
    public void onGameObjectSpawned(GameObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectSpawned(event.getGameObject());
        }
    }

    @Subscribe
    public void onGameObjectDespawned(GameObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectDespawned(event.getGameObject());
        }
    }

    @Subscribe
    public void onWallObjectSpawned(WallObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectSpawned(event.getWallObject());
        }
    }

    @Subscribe
    public void onWallObjectDespawned(WallObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectDespawned(event.getWallObject());
        }
    }

    @Subscribe
    public void onDecorativeObjectSpawned(DecorativeObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectSpawned(event.getDecorativeObject());
        }
    }

    @Subscribe
    public void onDecorativeObjectDespawned(DecorativeObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectDespawned(event.getDecorativeObject());
        }
    }

    @Subscribe
    public void onGroundObjectSpawned(GroundObjectSpawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectSpawned(event.getGroundObject());
        }
    }

    @Subscribe
    public void onGroundObjectDespawned(GroundObjectDespawned event) {
        ActiveRuntime active = runtime;

        if (active != null) {
            active.targets.onTileObjectDespawned(event.getGroundObject());
        }
    }

    private ActiveRuntime createRuntime() {
        GuideCatalog catalog = GuideRepository.loadFromClasspath(gson);
        AccountStateTracker.ProfileDependencies profile =
                new AccountStateTracker.ProfileDependencies(
                        new BankCacheStore(services.profileStorage, gson),
                        new TaskOverrideStore(services.profileStorage, gson),
                        Clock.systemUTC());
        AccountStateTracker tracker =
                new AccountStateTracker(catalog, new RuneLiteClientStateReader(client), profile);
        AutopilotSession session =
                new AutopilotSession(
                        catalog,
                        new AutopilotEngine(catalog, new RequirementEvaluator(catalog)),
                        new AutopilotSession.RuntimeCollaborators(
                                tracker, new ShortestPathBridge(eventBus, clientThread)));

        return new ActiveRuntime(catalog, tracker, session);
    }

    static final class RuneLiteServices {
        private final ProfileStorage profileStorage;
        private final Consumer<Overlay> addOverlay;
        private final Consumer<Overlay> removeOverlay;

        @Inject
        RuneLiteServices(ConfigManagerProfileStorage profileStorage, OverlayManager overlayManager) {
            this(profileStorage, overlayManager::add, overlayManager::remove);
        }

        RuneLiteServices(
                ProfileStorage profileStorage, Consumer<Overlay> addOverlay, Consumer<Overlay> removeOverlay) {
            this.profileStorage = profileStorage;
            this.addOverlay = addOverlay;
            this.removeOverlay = removeOverlay;
        }
    }

    private static final class ActiveRuntime {
        private final GuideCatalog catalog;
        private final AccountStateTracker tracker;
        private final AutopilotSession session;
        private final SceneTargetTracker targets;

        private ActiveRuntime(
                GuideCatalog catalog, AccountStateTracker tracker, AutopilotSession session) {
            this.catalog = catalog;
            this.tracker = tracker;
            this.session = session;
            targets = new SceneTargetTracker(catalog);
        }
    }
}
