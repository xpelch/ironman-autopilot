package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.route;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountStateTracker;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.BankCacheStore;
import com.ironmanautopilot.state.ClientStateReader;
import com.ironmanautopilot.state.InMemoryProfileStorage;
import com.ironmanautopilot.state.TaskOverrideStore;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;

final class OverlaySessionFixture {
    private static final String ROUTE = "route";

    final GuideCatalog catalog;
    final AutopilotSession session;
    private final AccountStateTracker tracker;
    private final AccountReader reader;

    OverlaySessionFixture(TaskDefinition task) {
        this(task, Map.of());
    }

    OverlaySessionFixture(TaskDefinition task, Map<Integer, Integer> inventory) {
        catalog = GuideCatalog.of(List.of(task), List.of(route(ROUTE, task.getId())));
        Gson gson = new GsonBuilder().create();
        InMemoryProfileStorage storage = new InMemoryProfileStorage();
        reader = new AccountReader(inventory);
        tracker = new AccountStateTracker(catalog, reader, new AccountStateTracker.ProfileDependencies(
            new BankCacheStore(storage, gson),
            new TaskOverrideStore(storage, gson),
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)));
        session = new AutopilotSession(
            catalog,
            new AutopilotEngine(catalog, new RequirementEvaluator(catalog)),
            new AutopilotSession.RuntimeCollaborators(tracker, new ShortestPathBridge(new EventBus(), new ClientThread())));
        session.configure(ROUTE, false);
    }

    void publishInitialSnapshot() {
        session.onLoggedIn();
        session.onGameTick();
    }

    void syncBank(Map<Integer, Integer> items) {
        reader.bankOpen = true;
        tracker.onItemContainerChanged(InventoryID.BANK, () -> items);
        session.onGameTick();
    }

    private static final class AccountReader implements ClientStateReader {
        private final Map<Integer, Integer> inventory;
        private boolean bankOpen;

        private AccountReader(Map<Integer, Integer> inventory) {
            this.inventory = inventory;
        }

        @Override
        public boolean isLoggedIn() {
            return true;
        }

        @Override
        public boolean isBankOpen() {
            return bankOpen;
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
            return QuestState.NOT_STARTED;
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
            return inventoryId == InventoryID.INV ? Optional.of(inventory) : Optional.empty();
        }

        @Override
        public Optional<WorldLocation> getPlayerLocation() {
            return Optional.empty();
        }
    }
}
