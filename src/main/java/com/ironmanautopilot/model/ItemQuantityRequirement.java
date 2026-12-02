package com.ironmanautopilot.model;

import java.util.Objects;
import lombok.Getter;

@Getter
public final class ItemQuantityRequirement implements Requirement {
    private final RequirementType type;
    private final int itemId;
    private final int quantity;

    public ItemQuantityRequirement(RequirementType type, int itemId, int quantity) {
        Objects.requireNonNull(type, "type");
        switch (type) {
            case ITEM_INVENTORY:
            case ITEM_BANK:
            case ITEM_OWNED:
                break;
            default:
                throw new IllegalArgumentException("Not an item requirement type: " + type);
        }

        this.type = type;
        this.itemId = itemId;
        this.quantity = quantity;
    }
}
