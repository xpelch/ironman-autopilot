package com.ironmanautopilot.state;

import java.util.Map;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public final class BankSnapshot {
    private static final BankSnapshot EMPTY = new BankSnapshot(Map.of(), 0);

    private final Map<Integer, Integer> items;
    private final long lastSyncEpochMs;

    public BankSnapshot(Map<Integer, Integer> items, long lastSyncEpochMs) {
        if (lastSyncEpochMs < 0) {
            throw new IllegalArgumentException("Bank sync timestamp must be non-negative");
        }

        this.items = Map.copyOf(items);
        for (Map.Entry<Integer, Integer> item : this.items.entrySet()) {
            if (item.getKey() < 0 || item.getValue() <= 0) {
                throw new IllegalArgumentException("Bank items require non-negative IDs and positive quantities");
            }
        }

        this.lastSyncEpochMs = lastSyncEpochMs;
    }

    public static BankSnapshot empty() {
        return EMPTY;
    }

    public boolean isSynced() {
        return lastSyncEpochMs > 0;
    }
}
