package com.ironmanautopilot.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

public final class TaskOverrideStoreTest {
    private final InMemoryProfileStorage storage = new InMemoryProfileStorage();
    private final TaskOverrideStore store = new TaskOverrideStore(storage, new GsonBuilder().create());

    @Test
    void load_savedOverrides_restoresBothSets() {
        TaskOverrideState state = new TaskOverrideState(Set.of("waterfall", "rune-mysteries"), Set.of("cloak"));
        store.save(state);

        TaskOverrideState loaded = store.load();

        assertEquals(state, loaded);
    }

    @Test
    void load_missingStorage_returnsEmptyOverrides() {
        TaskOverrideState loaded = store.load();

        assertEquals(TaskOverrideState.empty(), loaded);
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {
        "  ",
        "null",
        "{",
        "{}",
        "{\"manualCompletedTaskIds\":[],\"skippedTaskIds\":[]} {}",
        "{\"manualCompletedTaskIds\":[],\"skippedTaskIds\":null}",
        "{\"manualCompletedTaskIds\":\"waterfall\",\"skippedTaskIds\":[]}",
        "{\"manualCompletedTaskIds\":[\"waterfall\",1],\"skippedTaskIds\":[]}",
        "{\"manualCompletedTaskIds\":[\"waterfall\"],\"skippedTaskIds\":[null]}",
        "{\"manualCompletedTaskIds\":[\"waterfall\"],\"skippedTaskIds\":[\" \"]}"
    })
    void load_blankOrCorruptDocument_returnsEmptyOverrides(String json) {
        storage.write(TaskOverrideStore.KEY, json);

        TaskOverrideState loaded = store.load();

        assertEquals(TaskOverrideState.empty(), loaded);
    }

    @Test
    void clear_existingOverrides_unsetsOnlyOverrideKey() {
        store.save(new TaskOverrideState(Set.of("waterfall"), Set.of("cloak")));
        storage.write(BankCacheStore.KEY, "other profile data");

        store.clear();

        assertTrue(storage.read(TaskOverrideStore.KEY).isEmpty());
        assertEquals(TaskOverrideState.empty(), store.load());
        assertTrue(storage.read(BankCacheStore.KEY).isPresent());
    }

    @Test
    void taskOverrideState_mutableSources_preservesImmutableSets() {
        Set<String> completed = new HashSet<>(Set.of("waterfall"));
        Set<String> skipped = new HashSet<>(Set.of("cloak"));
        TaskOverrideState overrides = new TaskOverrideState(completed, skipped);

        completed.clear();
        skipped.clear();

        assertEquals(Set.of("waterfall"), overrides.getManualCompletedTaskIds());
        assertEquals(Set.of("cloak"), overrides.getSkippedTaskIds());
        assertThrows(UnsupportedOperationException.class, () -> overrides.getManualCompletedTaskIds().clear());
        assertThrows(UnsupportedOperationException.class, () -> overrides.getSkippedTaskIds().clear());
    }
}
