package com.ironmanautopilot.model;

import java.util.Objects;
import java.util.Optional;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public final class ItemRequirement {
    private final int itemId;
    private final int quantity;
    private final Optional<String> label;

    public ItemRequirement(int itemId, int quantity) {
        this(itemId, quantity, Optional.empty());
    }

    public ItemRequirement(int itemId, int quantity, String label) {
        this(itemId, quantity, Optional.of(Objects.requireNonNull(label, "label")));
    }

    private ItemRequirement(int itemId, int quantity, Optional<String> label) {
        if (itemId < 0) {
            throw new IllegalArgumentException("Field 'itemId' must be non-negative");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Field 'quantity' must be positive");
        }

        this.itemId = itemId;
        this.quantity = quantity;
        this.label = label;
    }
}
