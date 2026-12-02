package com.ironmanautopilot.state;

import com.google.inject.Inject;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.WorldLocation;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;

public final class AccountStateTracker {
    private static final AccountState EMPTY_STATE = AccountState.builder().build();

    private final GuideCatalog catalog;
    private final ClientStateReader clientReader;
    private final ProfileDependencies profile;
    private final Map<Skill, Integer> skillLevels = new EnumMap<>(Skill.class);
    private final Map<Skill, Integer> skillExperience = new EnumMap<>(Skill.class);
    private final Map<Quest, QuestState> questStates = new EnumMap<>(Quest.class);
    private final Map<Integer, Integer> varbits = new HashMap<>();
    private final Map<Integer, Integer> varps = new HashMap<>();

    private Map<Integer, Integer> inventory = Map.of();
    private Map<Integer, Integer> equipment = Map.of();
    private BankSnapshot bank = BankSnapshot.empty();
    private TaskOverrideState overrides = TaskOverrideState.empty();
    private Optional<WorldLocation> playerLocation = Optional.empty();
    private boolean sessionActive;
    private boolean fullSyncPending;
    private boolean questsDirty;
    private boolean dirty;
    private volatile AccountState currentState = EMPTY_STATE;

    @Inject
    public AccountStateTracker(GuideCatalog catalog, ClientStateReader clientReader, ProfileDependencies profile) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.clientReader = Objects.requireNonNull(clientReader, "clientReader");
        this.profile = Objects.requireNonNull(profile, "profile");
    }

    public void onLoggedIn() {
        onLoggedOut();
        bank = profile.bankCacheStore.load();
        overrides = profile.overrideStore.load();
        sessionActive = true;
        fullSyncPending = true;
        dirty = true;
    }

    public void onLoggedOut() {
        skillLevels.clear();
        skillExperience.clear();
        questStates.clear();
        varbits.clear();
        varps.clear();
        inventory = Map.of();
        equipment = Map.of();
        bank = BankSnapshot.empty();
        overrides = TaskOverrideState.empty();
        playerLocation = Optional.empty();
        sessionActive = false;
        fullSyncPending = false;
        questsDirty = false;
        dirty = false;
        currentState = EMPTY_STATE;
    }

    public void onStatChanged(Skill skill, int realLevel, int experience) {
        if (!sessionActive) {
            return;
        }

        Integer previousLevel = skillLevels.put(skill, realLevel);
        Integer previousExperience = skillExperience.put(skill, experience);
        dirty |= !Objects.equals(previousLevel, realLevel) || !Objects.equals(previousExperience, experience);
    }

    public void onVarbitChanged(int varbitId, int varpId, int value) {
        if (!sessionActive) {
            return;
        }

        questsDirty = true;

        if (varbitId >= 0 && catalog.getReferencedVarbitIds().contains(varbitId)) {
            dirty |= !Objects.equals(varbits.put(varbitId, value), value);
        }

        if (varpId >= 0 && catalog.getReferencedVarpIds().contains(varpId)) {
            // A varbit event carries the bitfield value even when it also names the containing varp.
            int varpValue = varbitId >= 0 ? clientReader.getVarpValue(varpId) : value;
            dirty |= !Objects.equals(varps.put(varpId, varpValue), varpValue);
        }
    }

    public void onItemContainerChanged(int containerId, Supplier<Map<Integer, Integer>> itemsSupplier) {
        if (!sessionActive) {
            return;
        }

        switch (containerId) {
            case InventoryID.INV:
                Map<Integer, Integer> inventoryItems = itemsSupplier.get();
                if (!inventory.equals(inventoryItems)) {
                    inventory = Map.copyOf(inventoryItems);
                    dirty = true;
                }
                break;
            case InventoryID.WORN:
                Map<Integer, Integer> equipmentItems = itemsSupplier.get();
                if (!equipment.equals(equipmentItems)) {
                    equipment = Map.copyOf(equipmentItems);
                    dirty = true;
                }
                break;
            case InventoryID.BANK:
                syncBankIfOpen(() -> Optional.of(itemsSupplier.get()));
                break;
            default:
                break;
        }
    }

    public void markTaskCompleted(String taskId) {
        saveOverrides(overrides.markCompleted(taskId));
    }

    public void unmarkTaskCompleted(String taskId) {
        saveOverrides(overrides.unmarkCompleted(taskId));
    }

    public void skipTask(String taskId) {
        saveOverrides(overrides.skip(taskId));
    }

    public void unskipTask(String taskId) {
        saveOverrides(overrides.unskip(taskId));
    }

    public void resetSkippedTasks() {
        saveOverrides(overrides.resetSkipped());
    }

    public Optional<AccountState> onGameTick() {
        if (!isLoggedIn()) {
            return Optional.empty();
        }

        if (fullSyncPending) {
            fullSync();
        } else if (questsDirty) {
            refreshQuests();
        }

        Optional<WorldLocation> location = clientReader.getPlayerLocation();
        if (!playerLocation.equals(location)) {
            playerLocation = location;
            dirty = true;
        }

        if (!dirty) {
            return Optional.empty();
        }

        AccountState.Builder snapshot = AccountState.builder()
            .skillLevels(skillLevels)
            .skillExperience(skillExperience)
            .questStates(questStates)
            .varbits(varbits)
            .varps(varps)
            .inventoryItems(inventory)
            .equipmentItems(equipment)
            .bankItems(bank.getItems())
            .lastBankSyncEpochMs(bank.getLastSyncEpochMs())
            .manualCompletedTaskIds(overrides.getManualCompletedTaskIds())
            .skippedTaskIds(overrides.getSkippedTaskIds());
        playerLocation.ifPresent(snapshot::playerLocation);

        currentState = snapshot.build();
        dirty = false;
        return Optional.of(currentState);
    }

    public AccountState getCurrentState() {
        return currentState;
    }

    boolean isLoggedIn() {
        return sessionActive && clientReader.isLoggedIn();
    }

    private void fullSync() {
        for (Skill skill : Skill.values()) {
            skillLevels.put(skill, clientReader.getRealSkillLevel(skill));
            skillExperience.put(skill, clientReader.getSkillExperience(skill));
        }

        refreshQuests();
        catalog.getReferencedVarbitIds().forEach(
            varbitId -> varbits.put(varbitId, clientReader.getVarbitValue(varbitId)));
        catalog.getReferencedVarpIds().forEach(varpId -> varps.put(varpId, clientReader.getVarpValue(varpId)));
        inventory = clientReader.readItemContainer(InventoryID.INV).map(Map::copyOf).orElseGet(Map::of);
        equipment = clientReader.readItemContainer(InventoryID.WORN).map(Map::copyOf).orElseGet(Map::of);
        syncBankIfOpen(() -> clientReader.readItemContainer(InventoryID.BANK));

        fullSyncPending = false;
    }

    private void refreshQuests() {
        questsDirty = false;

        for (Quest quest : catalog.getReferencedQuests()) {
            QuestState state = clientReader.getQuestState(quest);
            dirty |= questStates.put(quest, state) != state;
        }
    }

    private void saveBankSnapshot(Map<Integer, Integer> items) {
        BankSnapshot snapshot = new BankSnapshot(items, Instant.now(profile.clock).toEpochMilli());
        if (bank.equals(snapshot)) {
            return;
        }

        profile.bankCacheStore.save(snapshot);
        bank = snapshot;
        dirty = true;
    }

    private void syncBankIfOpen(Supplier<Optional<Map<Integer, Integer>>> itemsSupplier) {
        if (clientReader.isBankOpen()) {
            itemsSupplier.get().ifPresent(this::saveBankSnapshot);
        }
    }

    private void saveOverrides(TaskOverrideState state) {
        if (!sessionActive || overrides == state) {
            return;
        }

        profile.overrideStore.save(state);
        overrides = state;
        dirty = true;
    }


    public static final class ProfileDependencies {
        private final BankCacheStore bankCacheStore;
        private final TaskOverrideStore overrideStore;
        private final Clock clock;

        public ProfileDependencies(BankCacheStore bankCacheStore, TaskOverrideStore overrideStore, Clock clock) {
            this.bankCacheStore = Objects.requireNonNull(bankCacheStore, "bankCacheStore");
            this.overrideStore = Objects.requireNonNull(overrideStore, "overrideStore");
            this.clock = Objects.requireNonNull(clock, "clock");
        }
    }
}
