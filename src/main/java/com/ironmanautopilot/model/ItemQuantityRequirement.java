package com.ironmanautopilot.model;

import java.util.Objects;
import lombok.Getter;

public final class ItemQuantityRequirement implements Requirement {
    @Getter
    private final RequirementType type;
    private final ItemRequirement item;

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
        this.item = new ItemRequirement(itemId, quantity);
    }

    public int getItemId() {
        return item.getItemId();
    }

    public int getQuantity() {
        return item.getQuantity();
    }
}
