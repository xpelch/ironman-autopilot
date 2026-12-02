package com.ironmanautopilot.state;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.WorldLocation;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.runelite.api.Item;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

public final class AccountStateTrackerTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T16:00:00Z"), ZoneOffset.UTC);
    private static final String TASK_ID = "waterfall";
    private static final String OTHER_TASK_ID = "cloak";
    private static final int VARBIT = VarbitID.ARDOUGNE_EASY_REWARD;
    private static final int VARP = VarPlayerID.WATERFALL_QUEST;
    private static final int UNREFERENCED_VARBIT = VarbitID.FAIRY2_QUEENCURE_QUEST;
    private static final int UNREFERENCED_VARP = VarPlayerID.COOKQUEST;
    private static final int NO_VAR_ID = -1;
    private static final WorldLocation LOCATION = new WorldLocation(3200, 3200, 1);

    private final FakeClientStateReader client = new FakeClientStateReader();
    private final ProfileStorage storage = new InMemoryProfileStorage();
    private final Gson gson = new GsonBuilder().create();
    private final BankCacheStore bankCacheStore = new BankCacheStore(storage, gson);
    private final TaskOverrideStore overrideStore = new TaskOverrideStore(storage, gson);
    private final AccountStateTracker tracker = new AccountStateTracker(
        catalog(),
        client,
        new AccountStateTracker.ProfileDependencies(bankCacheStore, overrideStore, CLOCK));

    @Test
    void onGameTick_firstLoggedInTick_syncsLiveStateAndRetainsCachedBankWhenContainerIsAbsent() {
        BankSnapshot cachedBank = new BankSnapshot(Map.of(ItemID.COINS, 500), 10);
        bankCacheStore.save(cachedBank);
        overrideStore.save(new TaskOverrideState(Set.of(TASK_ID), Set.of(OTHER_TASK_ID)));
        client.levels.put(Skill.MINING, 30);
        client.experience.put(Skill.MINING, 13_363);
        client.quests.put(Quest.WATERFALL_QUEST, QuestState.FINISHED);
        client.varbits.put(VARBIT, 4);
        client.varps.put(VARP, 10);
        client.containers.put(InventoryID.INV, Map.of(ItemID.COINS, 12));
        client.containers.put(InventoryID.WORN, Map.of(ItemID.BRONZE_AXE, 1));
        client.bankOpen = true;
        client.location = Optional.of(LOCATION);
        tracker.onLoggedIn();

        AccountState current = tracker.onGameTick().orElseThrow();

        assertSame(current, tracker.getCurrentState());
        assertEquals(30, current.getSkillLevel(Skill.MINING));
        assertEquals(13_363, current.getSkillExperience(Skill.MINING));
        assertEquals(EnumSet.allOf(Skill.class), client.levelReads);
        assertEquals(EnumSet.allOf(Skill.class), client.experienceReads);
        assertEquals(QuestState.FINISHED, current.getQuestState(Quest.WATERFALL_QUEST));
        assertEquals(List.of(Quest.WATERFALL_QUEST), client.questReads);
        assertEquals(4, current.getVarbit(VARBIT));
        assertEquals(10, current.getVarp(VARP));
        assertEquals(List.of(VARBIT), client.varbitReads);
        assertEquals(List.of(VARP), client.varpReads);
        assertEquals(12, current.getInventoryQuantity(ItemID.COINS));
        assertEquals(1, current.getEquipmentQuantity(ItemID.BRONZE_AXE));
        assertEquals(Set.of(InventoryID.INV, InventoryID.WORN, InventoryID.BANK), Set.copyOf(client.containerReads));
        assertEquals(3, client.containerReads.size());
        assertEquals(500, current.getBankQuantity(ItemID.COINS));
        assertEquals(10, current.getLastBankSyncEpochMs());
        assertEquals(cachedBank, bankCacheStore.load());
        assertTrue(current.isManuallyCompleted(TASK_ID));
        assertTrue(current.isSkipped(OTHER_TASK_ID));
        assertEquals(Optional.of(LOCATION), current.getPlayerLocation());
    }

    @Test
    void onGameTick_firstTickWithLoadedEmptyBank_replacesCachedContents() {
        bankCacheStore.save(new BankSnapshot(Map.of(ItemID.COINS, 500), 10));
        client.containers.put(InventoryID.BANK, Map.of());
        client.bankOpen = true;
        tracker.onLoggedIn();

        AccountState current = tracker.onGameTick().orElseThrow();

        assertEquals(0, current.getBankQuantity(ItemID.COINS));
        assertTrue(current.hasBankSnapshot());
        assertEquals(new BankSnapshot(Map.of(), CLOCK.millis()), bankCacheStore.load());
    }

    @Test
    void onGameTick_firstTickWithClosedBank_skipsReadingBankContainer() {
        BankSnapshot cachedBank = new BankSnapshot(Map.of(ItemID.COINS, 500), 10);
        bankCacheStore.save(cachedBank);
        client.containers.put(InventoryID.BANK, Map.of());
        tracker.onLoggedIn();

        AccountState current = tracker.onGameTick().orElseThrow();

        assertEquals(Set.of(InventoryID.INV, InventoryID.WORN), Set.copyOf(client.containerReads));
        assertEquals(2, client.containerReads.size());
        assertEquals(500, current.getBankQuantity(ItemID.COINS));
        assertEquals(10, current.getLastBankSyncEpochMs());
        assertEquals(cachedBank, bankCacheStore.load());
    }

    @Test
    void onGameTick_unchangedClient_reusesSnapshotWithoutRefreshingQuestsOrContainers() {
        AccountState first = loginAndSync();
        client.questReads.clear();
        client.containerReads.clear();

        Optional<AccountState> next = tracker.onGameTick();

        assertTrue(next.isEmpty());
        assertSame(first, tracker.getCurrentState());
        assertTrue(client.questReads.isEmpty());
        assertTrue(client.containerReads.isEmpty());
    }

    @Test
    void onGameTick_clientStillLoggingIn_defersFullSyncUntilLoggedIn() {
        client.loggedIn = false;
        tracker.onLoggedIn();

        Optional<AccountState> next = tracker.onGameTick();

        assertTrue(next.isEmpty());
        assertTrue(client.levelReads.isEmpty());
        client.loggedIn = true;
        assertTrue(tracker.onGameTick().isPresent());
    }

    @Test
    void onStatChanged_skillGainsExperience_emitsUpdatedSnapshotOnNextTick() {
        AccountState first = loginAndSync();

        tracker.onStatChanged(Skill.MINING, 2, 100);

        assertSame(first, tracker.getCurrentState());
        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(2, current.getSkillLevel(Skill.MINING));
        assertEquals(100, current.getSkillExperience(Skill.MINING));
        assertEquals(1, first.getSkillLevel(Skill.MINING));
    }

    @Test
    void onStatChanged_sameLevelAndExperience_keepsSnapshotClean() {
        AccountState first = loginAndSync();

        tracker.onStatChanged(Skill.MINING, 1, 0);

        assertTrue(tracker.onGameTick().isEmpty());
        assertSame(first, tracker.getCurrentState());
    }

    @Test
    void onVarbitChanged_referencedBitfield_usesFullVarpValueAndRefreshesQuestsOnTick() {
        loginAndSync();
        client.questReads.clear();
        client.varps.put(VARP, 34);
        client.quests.put(Quest.WATERFALL_QUEST, QuestState.IN_PROGRESS);

        tracker.onVarbitChanged(VARBIT, VARP, 2);

        assertTrue(client.questReads.isEmpty());
        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(2, current.getVarbit(VARBIT));
        assertEquals(34, current.getVarp(VARP));
        assertEquals(QuestState.IN_PROGRESS, current.getQuestState(Quest.WATERFALL_QUEST));
        assertEquals(List.of(Quest.WATERFALL_QUEST), client.questReads);
    }

    @Test
    void onVarbitChanged_referencedVarpWithoutVarbit_usesEventValue() {
        loginAndSync();
        client.varpReads.clear();

        tracker.onVarbitChanged(NO_VAR_ID, VARP, 11);

        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(11, current.getVarp(VARP));
        assertEquals(0, current.getVarbit(VARBIT));
        assertTrue(client.varpReads.isEmpty());
    }

    @Test
    void onVarbitChanged_unreferencedIdsWithUnchangedQuest_rechecksQuestsWithoutRebuilding() {
        AccountState first = loginAndSync();
        client.questReads.clear();
        client.varpReads.clear();

        tracker.onVarbitChanged(UNREFERENCED_VARBIT, UNREFERENCED_VARP, 1);

        assertTrue(tracker.onGameTick().isEmpty());
        assertSame(first, tracker.getCurrentState());
        assertEquals(List.of(Quest.WATERFALL_QUEST), client.questReads);
        assertTrue(client.varpReads.isEmpty());
    }

    @Test
    void onVarbitChanged_unreferencedIdsWithChangedQuest_publishesOnlyQuestUpdate() {
        loginAndSync();
        client.quests.put(Quest.WATERFALL_QUEST, QuestState.FINISHED);

        tracker.onVarbitChanged(UNREFERENCED_VARBIT, UNREFERENCED_VARP, 1);

        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(QuestState.FINISHED, current.getQuestState(Quest.WATERFALL_QUEST));
        assertEquals(0, current.getVarbit(UNREFERENCED_VARBIT));
        assertEquals(0, current.getVarp(UNREFERENCED_VARP));
    }

    @ParameterizedTest
    @ValueSource(ints = {InventoryID.INV, InventoryID.WORN})
    void onItemContainerChanged_carriedItemContainer_snapshotsOnlyUpdatedContainer(int containerId) {
        loginAndSync();
        Map<Integer, Integer> items = new HashMap<>(Map.of(ItemID.BRONZE_AXE, 1));

        tracker.onItemContainerChanged(containerId, () -> items);

        items.clear();
        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(containerId == InventoryID.INV ? 1 : 0, current.getInventoryQuantity(ItemID.BRONZE_AXE));
        assertEquals(containerId == InventoryID.WORN ? 1 : 0, current.getEquipmentQuantity(ItemID.BRONZE_AXE));
        assertFalse(current.hasBankSnapshot());
    }

    @Test
    void onItemContainerChanged_bank_persistsSnapshotWithClockTimestamp() {
        loginAndSync();
        client.bankOpen = true;
        Map<Integer, Integer> items = Map.of(ItemID.COINS, 200);

        tracker.onItemContainerChanged(InventoryID.BANK, () -> items);

        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(200, current.getBankQuantity(ItemID.COINS));
        assertEquals(CLOCK.millis(), current.getLastBankSyncEpochMs());
        assertEquals(new BankSnapshot(items, CLOCK.millis()), bankCacheStore.load());
    }

    @Test
    void onItemContainerChanged_emptyBankAfterClose_keepsCachedSnapshot() {
        BankSnapshot cachedBank = new BankSnapshot(Map.of(ItemID.COINS, 500), 10);
        bankCacheStore.save(cachedBank);
        AccountState first = loginAndSync();

        tracker.onItemContainerChanged(InventoryID.BANK, () -> {
            throw new AssertionError("Closed bank slots should not be read");
        });

        assertTrue(tracker.onGameTick().isEmpty());
        assertSame(first, tracker.getCurrentState());
        assertEquals(cachedBank, bankCacheStore.load());
    }

    @Test
    void onItemContainerChanged_emptyOpenBank_persistsEmptySnapshotWithTimestamp() {
        bankCacheStore.save(new BankSnapshot(Map.of(ItemID.COINS, 500), 10));
        loginAndSync();
        client.bankOpen = true;

        tracker.onItemContainerChanged(InventoryID.BANK, Map::of);

        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(0, current.getBankQuantity(ItemID.COINS));
        assertEquals(CLOCK.millis(), current.getLastBankSyncEpochMs());
        assertEquals(new BankSnapshot(Map.of(), CLOCK.millis()), bankCacheStore.load());
    }

    @Test
    void onItemContainerChanged_unrelatedContainer_keepsSnapshotClean() {
        AccountState first = loginAndSync();

        tracker.onItemContainerChanged(InventoryID.TRADEOFFER, () -> Map.of(ItemID.COINS, 5));

        assertTrue(tracker.onGameTick().isEmpty());
        assertSame(first, tracker.getCurrentState());
    }

    @ParameterizedTest
    @MethodSource("itemStacks")
    void aggregateItems_itemStacks_returnsExpectedQuantities(Item[] items, Map<Integer, Integer> expected) {
        Map<Integer, Integer> quantities = RuneLiteClientStateReader.aggregateItems(items);

        assertEquals(expected, quantities);
    }

    @Test
    void onGameTick_playerMoves_emitsNewLocationOnlyOnce() {
        AccountState first = loginAndSync();
        client.location = Optional.of(LOCATION);

        AccountState current = tracker.onGameTick().orElseThrow();

        assertTrue(first.getPlayerLocation().isEmpty());
        assertEquals(Optional.of(LOCATION), current.getPlayerLocation());
        client.location = Optional.of(new WorldLocation(3200, 3200, 1));
        assertTrue(tracker.onGameTick().isEmpty());
    }

    @Test
    void onGameTick_playerLocationDisappears_clearsSnapshotLocation() {
        client.location = Optional.of(LOCATION);
        loginAndSync();
        client.location = Optional.empty();

        AccountState current = tracker.onGameTick().orElseThrow();

        assertTrue(current.getPlayerLocation().isEmpty());
    }

    @ParameterizedTest
    @MethodSource("overrideChanges")
    void onGameTick_taskOverrideChanges_persistsAndPublishesBothOverrideSets(
        TaskOverrideState before,
        BiConsumer<AccountStateTracker, String> change,
        TaskOverrideState after
    ) {
        overrideStore.save(before);
        loginAndSync();

        change.accept(tracker, TASK_ID);

        AccountState current = tracker.onGameTick().orElseThrow();
        assertEquals(after, overrideStore.load());
        assertEquals(after.getManualCompletedTaskIds().contains(TASK_ID), current.isManuallyCompleted(TASK_ID));
        assertEquals(after.getSkippedTaskIds().contains(TASK_ID), current.isSkipped(TASK_ID));
        assertEquals(after.getSkippedTaskIds().contains(OTHER_TASK_ID), current.isSkipped(OTHER_TASK_ID));
    }

    @Test
    void markTaskCompleted_alreadyCompleted_keepsSnapshotClean() {
        overrideStore.save(new TaskOverrideState(Set.of(TASK_ID), Set.of()));
        AccountState first = loginAndSync();

        tracker.markTaskCompleted(TASK_ID);

        assertTrue(tracker.onGameTick().isEmpty());
        assertSame(first, tracker.getCurrentState());
    }

    @Test
    void onLoggedOut_activeSession_clearsTransientStateAndRetainsPersistedData() {
        BankSnapshot cachedBank = new BankSnapshot(Map.of(ItemID.COINS, 200), 10);
        TaskOverrideState cachedOverrides = new TaskOverrideState(Set.of(TASK_ID), Set.of(OTHER_TASK_ID));
        bankCacheStore.save(cachedBank);
        overrideStore.save(cachedOverrides);
        client.levels.put(Skill.MINING, 30);
        client.experience.put(Skill.MINING, 13_363);
        client.quests.put(Quest.WATERFALL_QUEST, QuestState.FINISHED);
        client.varbits.put(VARBIT, 4);
        client.varps.put(VARP, 10);
        client.containers.put(InventoryID.INV, Map.of(ItemID.COINS, 12));
        client.containers.put(InventoryID.WORN, Map.of(ItemID.BRONZE_AXE, 1));
        client.location = Optional.of(LOCATION);
        loginAndSync();
        tracker.onStatChanged(Skill.MINING, 31, 14_000);

        tracker.onLoggedOut();

        AccountState current = tracker.getCurrentState();
        assertEquals(1, current.getSkillLevel(Skill.MINING));
        assertEquals(0, current.getSkillExperience(Skill.MINING));
        assertEquals(QuestState.NOT_STARTED, current.getQuestState(Quest.WATERFALL_QUEST));
        assertEquals(0, current.getVarbit(VARBIT));
        assertEquals(0, current.getVarp(VARP));
        assertEquals(0, current.getInventoryQuantity(ItemID.COINS));
        assertEquals(0, current.getEquipmentQuantity(ItemID.BRONZE_AXE));
        assertEquals(0, current.getBankQuantity(ItemID.COINS));
        assertFalse(current.hasBankSnapshot());
        assertFalse(current.isManuallyCompleted(TASK_ID));
        assertFalse(current.isSkipped(OTHER_TASK_ID));
        assertTrue(current.getPlayerLocation().isEmpty());
        assertTrue(tracker.onGameTick().isEmpty());
        assertEquals(cachedBank, bankCacheStore.load());
        assertEquals(cachedOverrides, overrideStore.load());
    }

    @Test
    void onItemContainerChanged_afterLogout_ignoresBankEvent() {
        loginAndSync();
        tracker.onLoggedOut();

        tracker.onItemContainerChanged(InventoryID.BANK, () -> Map.of(ItemID.COINS, 5));

        assertEquals(BankSnapshot.empty(), bankCacheStore.load());
        assertTrue(tracker.onGameTick().isEmpty());
    }

    private AccountState loginAndSync() {
        tracker.onLoggedIn();
        return tracker.onGameTick().orElseThrow();
    }

    private static GuideCatalog catalog() {
        return GuideCatalog.of(List.of(task(TASK_ID)
            .prerequisites(new AllOfRequirement(List.of(
                new VarbitRequirement(VARBIT, 1),
                new VarpRequirement(VARP, 1))))
            .completion(new QuestRequirement(Quest.WATERFALL_QUEST, QuestState.FINISHED))
            .build()), List.of());
    }

    private static Stream<Arguments> itemStacks() {
        return Stream.of(
            Arguments.of(new Item[0], Map.of()),
            Arguments.of(
                new Item[] {new Item(ItemID.COINS, 5), new Item(ItemID.COINS, 6)},
                Map.of(ItemID.COINS, 11)),
            Arguments.of(
                new Item[] {new Item(ItemID.MCANNONREMAINS, 1), new Item(-1, 4), new Item(ItemID.BRONZE_AXE, 0)},
                Map.of(ItemID.MCANNONREMAINS, 1)),
            Arguments.of(
                new Item[] {new Item(ItemID.COINS, Integer.MAX_VALUE), new Item(ItemID.COINS, 2)},
                Map.of(ItemID.COINS, Integer.MAX_VALUE)));
    }

    private static Stream<Arguments> overrideChanges() {
        TaskOverrideState empty = TaskOverrideState.empty();
        TaskOverrideState completed = new TaskOverrideState(Set.of(TASK_ID), Set.of());
        TaskOverrideState skipped = new TaskOverrideState(Set.of(), Set.of(TASK_ID));
        TaskOverrideState multiple = new TaskOverrideState(Set.of(TASK_ID), Set.of(TASK_ID, OTHER_TASK_ID));

        return Stream.of(
            overrideChange(empty, AccountStateTracker::markTaskCompleted, completed),
            overrideChange(completed, AccountStateTracker::unmarkTaskCompleted, empty),
            overrideChange(empty, AccountStateTracker::skipTask, skipped),
            overrideChange(skipped, AccountStateTracker::unskipTask, empty),
            overrideChange(multiple, (tracker, taskId) -> tracker.resetSkippedTasks(), completed));
    }

    private static Arguments overrideChange(
        TaskOverrideState before,
        BiConsumer<AccountStateTracker, String> change,
        TaskOverrideState after
    ) {
        return Arguments.of(before, change, after);
    }

    private static final class FakeClientStateReader implements ClientStateReader {
        private final Map<Skill, Integer> levels = new EnumMap<>(Skill.class);
        private final Map<Skill, Integer> experience = new EnumMap<>(Skill.class);
        private final Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
        private final Map<Integer, Integer> varbits = new HashMap<>();
        private final Map<Integer, Integer> varps = new HashMap<>();
        private final Map<Integer, Map<Integer, Integer>> containers = new HashMap<>();
        private final Set<Skill> levelReads = EnumSet.noneOf(Skill.class);
        private final Set<Skill> experienceReads = EnumSet.noneOf(Skill.class);
        private final List<Quest> questReads = new ArrayList<>();
        private final List<Integer> varbitReads = new ArrayList<>();
        private final List<Integer> varpReads = new ArrayList<>();
        private final List<Integer> containerReads = new ArrayList<>();
        private Optional<WorldLocation> location = Optional.empty();
        private boolean loggedIn = true;
        private boolean bankOpen;

        @Override
        public boolean isLoggedIn() {
            return loggedIn;
        }

        @Override
        public boolean isBankOpen() {
            return bankOpen;
        }

        @Override
        public int getRealSkillLevel(Skill skill) {
            levelReads.add(skill);
            return levels.getOrDefault(skill, 1);
        }

        @Override
        public int getSkillExperience(Skill skill) {
            experienceReads.add(skill);
            return experience.getOrDefault(skill, 0);
        }

        @Override
        public QuestState getQuestState(Quest quest) {
            questReads.add(quest);
            return quests.getOrDefault(quest, QuestState.NOT_STARTED);
        }

        @Override
        public int getVarbitValue(int varbitId) {
            varbitReads.add(varbitId);
            return varbits.getOrDefault(varbitId, 0);
        }

        @Override
        public int getVarpValue(int varpId) {
            varpReads.add(varpId);
            return varps.getOrDefault(varpId, 0);
        }

        @Override
        public Optional<Map<Integer, Integer>> readItemContainer(int inventoryId) {
            containerReads.add(inventoryId);
            return Optional.ofNullable(containers.get(inventoryId));
        }

        @Override
        public Optional<WorldLocation> getPlayerLocation() {
            return location;
        }
    }
}
