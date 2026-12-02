package com.ironmanautopilot.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

public final class BankCacheStoreTest {
    private final InMemoryProfileStorage storage = new InMemoryProfileStorage();
    private final BankCacheStore store = new BankCacheStore(storage, new GsonBuilder().create());

    @Test
    void load_savedSnapshot_restoresItemsAndTimestamp() {
        BankSnapshot snapshot = new BankSnapshot(
            Map.of(ItemID.COINS, 500, ItemID.MCANNONREMAINS, 1),
            1_760_000_000_000L);
        store.save(snapshot);

        BankSnapshot loaded = store.load();

        assertEquals(snapshot, loaded);
        assertTrue(loaded.isSynced());
    }

    @Test
    void load_savedEmptyBank_preservesSyncTimestamp() {
        store.save(new BankSnapshot(Map.of(), 10));

        BankSnapshot loaded = store.load();

        assertEquals(Map.of(), loaded.getItems());
        assertEquals(10, loaded.getLastSyncEpochMs());
        assertTrue(loaded.isSynced());
    }

    @Test
    void load_missingStorage_returnsUnsyncedSnapshot() {
        BankSnapshot loaded = store.load();

        assertEquals(BankSnapshot.empty(), loaded);
        assertFalse(loaded.isSynced());
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {
        "  ",
        "[",
        "null",
        "[]",
        "{}",
        "{items:{},lastSyncEpochMs:1}",
        "{\"items\":{},\"lastSyncEpochMs\":1} false",
        "{\"items\":{},\"lastSyncEpochMs\":-1}",
        "{\"items\":{},\"lastSyncEpochMs\":9223372036854775808}",
        "{\"items\":{},\"lastSyncEpochMs\":\"1\"}",
        "{\"items\":{},\"lastSyncEpochMs\":1.5}",
        "{\"items\":{\"" + ItemID.COINS + "\":0,\"" + ItemID.COINS + "\":1},\"lastSyncEpochMs\":1}",
        "{\"items\":{\"" + ItemID.COINS + "\":{\"nested\":1}},\"lastSyncEpochMs\":1}"
    })
    void load_blankOrCorruptDocument_returnsEmptySnapshot(String json) {
        storage.write(BankCacheStore.KEY, json);

        BankSnapshot loaded = store.load();

        assertEquals(BankSnapshot.empty(), loaded);
    }

    @ParameterizedTest
    @CsvSource({
        "-1, 1",
        "not-an-id, 1",
        "2147483648, 1",
        ItemID.COINS + ", 0",
        ItemID.COINS + ", -1",
        ItemID.COINS + ", 1.5",
        ItemID.COINS + ", 2147483648",
        ItemID.COINS + ", \"1\"",
        ItemID.COINS + ", true",
        ItemID.COINS + ", null"
    })
    void load_invalidItemEntry_discardsEntireSnapshot(String itemKey, String quantity) {
        storage.write(
            BankCacheStore.KEY,
            "{\"items\":{\"" + ItemID.BRONZE_AXE + "\":1,\"" + itemKey + "\":" + quantity + "},\"lastSyncEpochMs\":1}");

        BankSnapshot loaded = store.load();

        assertEquals(BankSnapshot.empty(), loaded);
    }

    @Test
    void clear_existingSnapshot_unsetsOnlyBankCacheKey() {
        store.save(new BankSnapshot(Map.of(ItemID.COINS, 1), 10));
        storage.write(TaskOverrideStore.KEY, "other profile data");

        store.clear();

        assertTrue(storage.read(BankCacheStore.KEY).isEmpty());
        assertEquals(BankSnapshot.empty(), store.load());
        assertTrue(storage.read(TaskOverrideStore.KEY).isPresent());
    }

    @Test
    void getItems_mutableSource_preservesImmutableSnapshot() {
        Map<Integer, Integer> items = new HashMap<>(Map.of(ItemID.COINS, 1));
        BankSnapshot snapshot = new BankSnapshot(items, 10);

        items.clear();

        assertEquals(Map.of(ItemID.COINS, 1), snapshot.getItems());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.getItems().clear());
    }
}
