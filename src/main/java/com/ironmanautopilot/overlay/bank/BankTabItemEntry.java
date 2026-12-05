package com.ironmanautopilot.overlay.bank;

import java.util.Objects;
import java.util.Optional;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public final class BankTabItemEntry {
    private final int itemId;
    private final int requiredQuantity;
    private final long carriedQuantity;
    private final int bankQuantity;
    private final Optional<String> label;
    private final BankTabItemStatus status;

    public BankTabItemEntry(
            int itemId,
            int requiredQuantity,
            long carriedQuantity,
            int bankQuantity,
            Optional<String> label,
            BankTabItemStatus status) {
        if (itemId < 0) {
            throw new IllegalArgumentException("Field 'itemId' must be non-negative");
        }
        if (requiredQuantity <= 0) {
            throw new IllegalArgumentException("Field 'requiredQuantity' must be positive");
        }
        if (carriedQuantity < 0) {
            throw new IllegalArgumentException("Field 'carriedQuantity' must be non-negative");
        }
        if (bankQuantity < 0) {
            throw new IllegalArgumentException("Field 'bankQuantity' must be non-negative");
        }

        this.itemId = itemId;
        this.requiredQuantity = requiredQuantity;
        this.carriedQuantity = carriedQuantity;
        this.bankQuantity = bankQuantity;
        this.label = Objects.requireNonNull(label, "label");
        this.status = Objects.requireNonNull(status, "status");
    }

    public long getOwnedQuantity() {
        return carriedQuantity + bankQuantity;
    }

    public long getMissingQuantity() {
        return Math.max(0L, requiredQuantity - carriedQuantity);
    }

    public String getDisplayLabel() {
        return label.filter(text -> !text.isBlank()).orElse("Item #" + itemId);
    }
}
