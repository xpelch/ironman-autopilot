package com.ironmanautopilot.engine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class MissingItemIndex {
    private static final int HASH_MULTIPLIER = 0x9E3779B9;
    private static final int MINIMUM_CAPACITY = 2;

    private final Entry[] entries;
    private final int hashShift;

    MissingItemIndex(List<MissingItem> missingItems) {
        Map<Integer, MissingItem> firstById = new HashMap<>();

        for (MissingItem missing : missingItems) {
            firstById.putIfAbsent(missing.getRequirement().getItemId(), missing);
        }

        int capacity = Math.max(MINIMUM_CAPACITY, Integer.highestOneBit(firstById.size()) << 2);
        entries = new Entry[capacity];
        hashShift = Integer.numberOfLeadingZeros(capacity) + 1;
        Map<Integer, MissingItem> immutableItems = Map.copyOf(firstById);
        immutableItems.forEach(
                (itemId, missing) -> entries[findSlot(itemId)] = new Entry(itemId, missing));
    }

    Optional<MissingItem> find(int itemId) {
        Entry entry = entries[findSlot(itemId)];
        return entry == null ? Optional.empty() : entry.missing;
    }

    private int findSlot(int itemId) {
        // Primitive probes and cached results keep bank slot lookups allocation-free.
        int index = (itemId * HASH_MULTIPLIER) >>> hashShift;

        while (entries[index] != null && entries[index].itemId != itemId) {
            index = (index + 1) & (entries.length - 1);
        }

        return index;
    }

    private static final class Entry {
        private final int itemId;
        private final Optional<MissingItem> missing;

        private Entry(int itemId, MissingItem missing) {
            this.itemId = itemId;
            this.missing = Optional.of(missing);
        }
    }
}
