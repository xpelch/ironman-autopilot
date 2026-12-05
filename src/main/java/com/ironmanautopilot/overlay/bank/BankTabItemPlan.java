package com.ironmanautopilot.overlay.bank;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntUnaryOperator;

public final class BankTabItemPlan {
    static final String TELEPORT_ITEM_LABEL = "Teleport item";

    private static final int TELEPORT_REQUIRED_QUANTITY = 1;
    private static final BankTabItemPlan EMPTY = new BankTabItemPlan("", List.of(), Set.of());

    private final String activeTaskTitle;
    private final List<BankTabItemEntry> allItems;
    private final List<BankTabItemEntry> carriedItems;
    private final List<BankTabItemEntry> inBankItems;
    private final List<BankTabItemEntry> missingItems;
    private final Set<Integer> matchingItemIds;

    private BankTabItemPlan(
            String activeTaskTitle,
            List<BankTabItemEntry> entries,
            Set<Integer> extraMatchingItemIds) {
        this.activeTaskTitle = Objects.requireNonNull(activeTaskTitle, "activeTaskTitle");
        allItems = List.copyOf(entries);

        List<BankTabItemEntry> carried = new ArrayList<>();
        List<BankTabItemEntry> inBank = new ArrayList<>();
        List<BankTabItemEntry> missing = new ArrayList<>();
        Set<Integer> matchingIds = new LinkedHashSet<>();

        for (BankTabItemEntry entry : allItems) {
            matchingIds.add(entry.getItemId());
            switch (entry.getStatus()) {
                case CARRIED:
                    carried.add(entry);
                    break;
                case IN_BANK:
                    inBank.add(entry);
                    break;
                case MISSING:
                    missing.add(entry);
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported bank tab item status: " + entry.getStatus());
            }
        }
        matchingIds.addAll(extraMatchingItemIds);

        carriedItems = List.copyOf(carried);
        inBankItems = List.copyOf(inBank);
        missingItems = List.copyOf(missing);
        matchingItemIds = Collections.unmodifiableSet(matchingIds);
    }

    public static BankTabItemPlan fromSnapshot(SessionViewSnapshot snapshot) {
        return fromSnapshot(snapshot, IntUnaryOperator.identity());
    }

    public static BankTabItemPlan fromSnapshot(
            SessionViewSnapshot snapshot,
            IntUnaryOperator canonicalizeItemId) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(canonicalizeItemId, "canonicalizeItemId");

        if (!snapshot.isLoggedIn()) {
            return EMPTY;
        }

        AutopilotSnapshot autopilot = snapshot.getAutopilotSnapshot().orElse(null);
        if (autopilot == null || autopilot.getActiveTask().isEmpty()) {
            return EMPTY;
        }

        TaskDefinition activeTask = autopilot.getActiveTask().orElseThrow();
        Optional<StepDefinition> activeStep = autopilot.getActiveStep();
        Map<Integer, MergedRequirement> mergedByItemId = new LinkedHashMap<>();
        Set<Integer> teleportCandidateIds = new LinkedHashSet<>();

        activeStep.ifPresent(step -> addRequirements(mergedByItemId, step.getItems(), canonicalizeItemId));
        addRequirements(mergedByItemId, activeTask.getRecommendedItems(), canonicalizeItemId);
        activeStep.ifPresent(
                step -> addTeleportCandidates(teleportCandidateIds, step.getTeleportItemIds(), canonicalizeItemId));
        addTeleportCandidates(teleportCandidateIds, activeTask.getTeleportItemIds(), canonicalizeItemId);

        AccountState accountState = snapshot.getAccountState();
        List<BankTabItemEntry> entries = new ArrayList<>(mergedByItemId.size() + 1);
        for (Map.Entry<Integer, MergedRequirement> pair : mergedByItemId.entrySet()) {
            entries.add(classifyEntry(pair.getKey(), pair.getValue(), accountState));
        }

        resolveOptionalTeleportEntry(teleportCandidateIds, mergedByItemId, accountState)
                .ifPresent(entries::add);

        return new BankTabItemPlan(activeTask.getTitle(), entries, teleportCandidateIds);
    }

    public List<BankTabItemEntry> getCarriedItems() {
        return carriedItems;
    }

    public List<BankTabItemEntry> getInBankItems() {
        return inBankItems;
    }

    public List<BankTabItemEntry> getMissingItems() {
        return missingItems;
    }

    public List<BankTabItemEntry> getAllItems() {
        return allItems;
    }

    public Set<Integer> getMatchingItemIds() {
        return matchingItemIds;
    }

    public boolean hasBankableMissingItems() {
        return !inBankItems.isEmpty();
    }

    public String getActiveTaskTitle() {
        return activeTaskTitle;
    }

    public boolean isEmpty() {
        return allItems.isEmpty() && matchingItemIds.isEmpty();
    }

    private static void addRequirements(
            Map<Integer, MergedRequirement> mergedByItemId,
            List<ItemRequirement> requirements,
            IntUnaryOperator canonicalizeItemId) {
        for (ItemRequirement requirement : requirements) {
            int canonicalItemId = canonicalizeItemId.applyAsInt(requirement.getItemId());
            if (canonicalItemId < 0) {
                continue;
            }

            mergeItem(mergedByItemId, canonicalItemId, requirement.getQuantity(), requirement.getLabel());
        }
    }

    private static void addTeleportCandidates(
            Set<Integer> teleportCandidateIds,
            Set<Integer> teleportItemIds,
            IntUnaryOperator canonicalizeItemId) {
        for (int teleportItemId : teleportItemIds) {
            int canonicalItemId = canonicalizeItemId.applyAsInt(teleportItemId);
            if (canonicalItemId < 0) {
                continue;
            }

            teleportCandidateIds.add(canonicalItemId);
        }
    }

    private static Optional<BankTabItemEntry> resolveOptionalTeleportEntry(
            Set<Integer> teleportCandidateIds,
            Map<Integer, MergedRequirement> mergedByItemId,
            AccountState accountState) {
        if (teleportCandidateIds.isEmpty()) {
            return Optional.empty();
        }

        int firstBankedTeleportId = -1;
        int firstBankedQuantity = 0;

        for (int teleportItemId : teleportCandidateIds) {
            if (accountState.getOnPersonQuantity(teleportItemId) > 0) {
                return Optional.empty();
            }

            int bankQuantity = accountState.getBankQuantity(teleportItemId);
            if (bankQuantity > 0) {
                if (mergedByItemId.containsKey(teleportItemId)) {
                    return Optional.empty();
                }

                if (firstBankedTeleportId < 0) {
                    firstBankedTeleportId = teleportItemId;
                    firstBankedQuantity = bankQuantity;
                }
            }
        }

        if (firstBankedTeleportId < 0) {
            return Optional.empty();
        }

        return Optional.of(new BankTabItemEntry(
                firstBankedTeleportId,
                TELEPORT_REQUIRED_QUANTITY,
                0L,
                firstBankedQuantity,
                Optional.of(TELEPORT_ITEM_LABEL),
                BankTabItemStatus.IN_BANK));
    }

    private static void mergeItem(
            Map<Integer, MergedRequirement> mergedByItemId,
            int canonicalItemId,
            int quantity,
            Optional<String> label) {
        MergedRequirement existing = mergedByItemId.get(canonicalItemId);
        if (existing == null) {
            mergedByItemId.put(canonicalItemId, new MergedRequirement(quantity, label));
            return;
        }

        existing.merge(quantity, label);
    }

    private static BankTabItemEntry classifyEntry(
            int itemId,
            MergedRequirement mergedRequirement,
            AccountState accountState) {
        long carriedQuantity = accountState.getOnPersonQuantity(itemId);
        int bankQuantity = accountState.getBankQuantity(itemId);
        BankTabItemStatus status = classifyStatus(carriedQuantity, bankQuantity, mergedRequirement.requiredQuantity);

        return new BankTabItemEntry(
                itemId,
                mergedRequirement.requiredQuantity,
                carriedQuantity,
                bankQuantity,
                mergedRequirement.label,
                status);
    }

    private static BankTabItemStatus classifyStatus(
            long carriedQuantity,
            int bankQuantity,
            int requiredQuantity) {
        if (carriedQuantity >= requiredQuantity) {
            return BankTabItemStatus.CARRIED;
        }
        if (bankQuantity > 0) {
            return BankTabItemStatus.IN_BANK;
        }
        return BankTabItemStatus.MISSING;
    }

    private static final class MergedRequirement {
        private int requiredQuantity;
        private Optional<String> label;

        private MergedRequirement(int requiredQuantity, Optional<String> label) {
            this.requiredQuantity = requiredQuantity;
            this.label = label;
        }

        private void merge(int nextQuantity, Optional<String> nextLabel) {
            if (nextQuantity > requiredQuantity) {
                requiredQuantity = nextQuantity;
            }
            if (label.isEmpty() && nextLabel.isPresent()) {
                label = nextLabel;
            }
        }
    }
}
