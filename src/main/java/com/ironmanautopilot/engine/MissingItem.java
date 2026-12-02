package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.ItemRequirement;
import java.util.Objects;
import lombok.Getter;

@Getter
public final class MissingItem {
    private final ItemRequirement requirement;
    private final int ownedOnPersonQuantity;
    private final int bankQuantity;

    MissingItem(ItemRequirement requirement, int ownedOnPersonQuantity, int bankQuantity) {
        this.requirement = Objects.requireNonNull(requirement, "requirement");
        this.ownedOnPersonQuantity = ownedOnPersonQuantity;
        this.bankQuantity = bankQuantity;
    }

    public int getMissingQuantity() {
        return requirement.getQuantity() - ownedOnPersonQuantity;
    }
}
