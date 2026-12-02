package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.state.AccountState;
import lombok.Value;

@Value
public class ItemChecklistRow {
    int itemId;
    String label;
    int requiredQuantity;
    long onPersonQuantity;
    int bankQuantity;
    boolean bankSynced;
    ItemChecklistStatus status;
    String statusSummary;

    ItemChecklistRow(ItemRequirement requirement, AccountState state) {
        itemId = requirement.getItemId();
        label = requirement.getLabel().orElseGet(() -> "Item #" + itemId);
        requiredQuantity = requirement.getQuantity();
        onPersonQuantity = state.getOnPersonQuantity(itemId);
        bankQuantity = state.getBankQuantity(itemId);
        bankSynced = state.hasBankSnapshot();
        status = getStatusForQuantities(state);
        statusSummary = formatStatus();
    }

    private ItemChecklistStatus getStatusForQuantities(AccountState state) {
        if (state.hasOnPersonQuantity(itemId, requiredQuantity)) {
            return ItemChecklistStatus.ON_PERSON;
        }

        return bankSynced && bankQuantity > 0 ? ItemChecklistStatus.IN_BANK : ItemChecklistStatus.MISSING;
    }

    private String formatStatus() {
        String ratio = onPersonQuantity + "/" + requiredQuantity;

        if (status == ItemChecklistStatus.ON_PERSON) {
            return ratio;
        }

        return ratio + (bankSynced ? " (" + bankQuantity + " bank)" : " (sync bank)");
    }
}
