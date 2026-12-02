package com.ironmanautopilot.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import net.runelite.api.gameval.ItemID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

final class ItemQuantityRequirementTest {
    @ParameterizedTest(name = "{0} accepts item ID zero")
    @EnumSource(value = RequirementType.class, names = {"ITEM_INVENTORY", "ITEM_BANK", "ITEM_OWNED"})
    void constructor_zeroItemId_acceptsRequirement(RequirementType type) {
        ItemQuantityRequirement requirement = new ItemQuantityRequirement(type, ItemID.MCANNONREMAINS, 1);

        assertEquals(0, requirement.getItemId());
        assertEquals(1, requirement.getQuantity());
    }

    @Test
    void constructor_negativeItemId_rejectsRequirement() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new ItemQuantityRequirement(RequirementType.ITEM_OWNED, -1, 1));
    }

    @ParameterizedTest(name = "quantity {0} is invalid")
    @ValueSource(ints = {0, -1})
    void constructor_nonPositiveQuantity_rejectsRequirement(int quantity) {
        assertThrows(
            IllegalArgumentException.class,
            () -> new ItemQuantityRequirement(RequirementType.ITEM_OWNED, ItemID.COINS, quantity));
    }

    @Test
    void constructor_nonItemType_rejectsRequirement() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new ItemQuantityRequirement(RequirementType.SKILL, ItemID.COINS, 1));
    }
}
