package com.ironmanautopilot.overlay.bank;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.BankTabSessionFixture;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
import org.junit.jupiter.api.Test;

final class BankTabItemPlanTest {
    @Test
    void fromSnapshot_stepRecommendedAndTeleportItems_aggregatesDeduplicatesMergesMaxAndPreservesOrder() {
        Set<Integer> stepTeleports = new LinkedHashSet<>(List.of(
                ItemID.POH_TABLET_VARROCKTELEPORT,
                ItemID.SPADE));
        Set<Integer> taskTeleports = new LinkedHashSet<>(List.of(
                ItemID.POH_TABLET_VARROCKTELEPORT,
                ItemID.POH_TABLET_LUMBRIDGETELEPORT));
        TaskDefinition activeTask = task("prep-task")
                .recommendedItems(List.of(
                        new ItemRequirement(ItemID.COINS, 250, "Coins"),
                        new ItemRequirement(ItemID.ROPE, 2, "Rope")))
                .teleportItemIds(taskTeleports)
                .steps(List.of(
                        StepDefinition.builder(StepType.WITHDRAW_BANK, "Withdraw gear")
                                .items(List.of(
                                        new ItemRequirement(ItemID.COINS, 100),
                                        new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                                .teleportItemIds(stepTeleports)
                                .build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(activeTask);
        fixture.publishInitialSnapshot();

        BankTabItemPlan plan = BankTabItemPlan.fromSnapshot(fixture.session.getViewSnapshot());

        assertEquals("Task prep-task", plan.getActiveTaskTitle());
        List<Integer> orderedIds = plan.getAllItems().stream()
                .map(BankTabItemEntry::getItemId)
                .collect(Collectors.toList());
        assertEquals(
                List.of(ItemID.COINS, ItemID.SPADE, ItemID.ROPE),
                orderedIds);
        assertEquals(
                Set.of(
                        ItemID.COINS,
                        ItemID.SPADE,
                        ItemID.ROPE,
                        ItemID.POH_TABLET_VARROCKTELEPORT,
                        ItemID.POH_TABLET_LUMBRIDGETELEPORT),
                plan.getMatchingItemIds());

        BankTabItemEntry coinsEntry = plan.getAllItems().get(0);
        assertEquals(250, coinsEntry.getRequiredQuantity());
        assertEquals(Optional.of("Coins"), coinsEntry.getLabel());
        assertTrue(plan.getMissingItems().stream()
                .noneMatch(entry -> entry.getItemId() == ItemID.POH_TABLET_VARROCKTELEPORT
                        || entry.getItemId() == ItemID.POH_TABLET_LUMBRIDGETELEPORT));
    }

    @Test
    void fromSnapshot_carryingOneTeleportVariant_suppressesMissingAndBankableWhileMatchingAllVariants() {
        Set<Integer> duelingVariants = new LinkedHashSet<>(List.of(
                ItemID.RING_OF_DUELING_8,
                ItemID.RING_OF_DUELING_7,
                ItemID.RING_OF_DUELING_1));
        Set<Integer> cloakVariants = new LinkedHashSet<>(List.of(
                ItemID.ARDY_CAPE_EASY,
                ItemID.ARDY_CAPE_MEDIUM,
                ItemID.ARDY_CAPE_HARD,
                ItemID.ARDY_CAPE_ELITE));
        TaskDefinition activeTask = task("teleport-carried")
                .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 100, "Coins")))
                .teleportItemIds(cloakVariants)
                .steps(List.of(
                        StepDefinition.builder(StepType.NOTE, "Travel out")
                                .teleportItemIds(duelingVariants)
                                .build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(
                activeTask,
                Map.of(ItemID.COINS, 100, ItemID.RING_OF_DUELING_1, 1),
                Map.of(ItemID.ARDY_CAPE_ELITE, 1),
                Map.of());
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.RING_OF_DUELING_8, 2, ItemID.RING_OF_DUELING_7, 1));

        BankTabItemPlan plan = BankTabItemPlan.fromSnapshot(fixture.session.getViewSnapshot());

        assertEquals(1, plan.getCarriedItems().size());
        assertTrue(plan.getInBankItems().isEmpty());
        assertTrue(plan.getMissingItems().isEmpty());
        assertFalse(plan.hasBankableMissingItems());
        assertTrue(plan.getMatchingItemIds().containsAll(duelingVariants));
        assertTrue(plan.getMatchingItemIds().containsAll(cloakVariants));
        assertTrue(plan.getMatchingItemIds().contains(ItemID.COINS));
    }

    @Test
    void fromSnapshot_bankedTeleportVariantsWithoutCarriedOne_surfacesSingleOptionalInBankEntry() {
        Set<Integer> duelingVariants = new LinkedHashSet<>(List.of(
                ItemID.RING_OF_DUELING_8,
                ItemID.RING_OF_DUELING_7,
                ItemID.RING_OF_DUELING_1));
        TaskDefinition activeTask = task("teleport-in-bank")
                .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 100, "Coins")))
                .steps(List.of(
                        StepDefinition.builder(StepType.NOTE, "Grab teleport")
                                .teleportItemIds(duelingVariants)
                                .build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(
                activeTask,
                Map.of(ItemID.COINS, 100),
                Map.of(),
                Map.of());
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.RING_OF_DUELING_8, 1, ItemID.RING_OF_DUELING_7, 3));

        BankTabItemPlan plan = BankTabItemPlan.fromSnapshot(fixture.session.getViewSnapshot());

        assertEquals(1, plan.getCarriedItems().size());
        assertEquals(1, plan.getInBankItems().size());
        assertTrue(plan.getMissingItems().isEmpty());
        assertTrue(plan.hasBankableMissingItems());
        BankTabItemEntry teleportEntry = plan.getInBankItems().get(0);
        assertEquals(ItemID.RING_OF_DUELING_8, teleportEntry.getItemId());
        assertEquals(BankTabItemPlan.TELEPORT_ITEM_LABEL, teleportEntry.getDisplayLabel());
        assertEquals(BankTabItemStatus.IN_BANK, teleportEntry.getStatus());
        assertTrue(plan.getMatchingItemIds().containsAll(duelingVariants));
    }

    @Test
    void fromSnapshot_zeroOwnedTeleportVariants_omitsRawMissingSpamWhileRetainingFilterMatches() {
        Set<Integer> duelingVariants = new LinkedHashSet<>(List.of(
                ItemID.RING_OF_DUELING_8,
                ItemID.RING_OF_DUELING_7,
                ItemID.RING_OF_DUELING_1));
        TaskDefinition activeTask = task("teleport-none-owned")
                .steps(List.of(
                        StepDefinition.builder(StepType.NOTE, "Walk if needed")
                                .teleportItemIds(duelingVariants)
                                .build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(activeTask);
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of());

        BankTabItemPlan plan = BankTabItemPlan.fromSnapshot(fixture.session.getViewSnapshot());

        assertTrue(plan.getMissingItems().isEmpty());
        assertTrue(plan.getInBankItems().isEmpty());
        assertTrue(plan.getCarriedItems().isEmpty());
        assertFalse(plan.hasBankableMissingItems());
        assertFalse(plan.isEmpty());
        assertEquals(duelingVariants, plan.getMatchingItemIds());
    }

    @Test
    void fromSnapshot_mixedAccountState_classifiesCarriedInBankAndMissing() {
        TaskDefinition activeTask = task("mixed-status")
                .recommendedItems(List.of(
                        new ItemRequirement(ItemID.COINS, 100, "Coins"),
                        new ItemRequirement(ItemID.BRONZE_AXE, 1, "Bronze axe"),
                        new ItemRequirement(ItemID.SPADE, 1, "Spade"),
                        new ItemRequirement(ItemID.ROPE, 2, "Rope")))
                .steps(List.of(StepDefinition.builder(StepType.NOTE, "Prepare supplies").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(
                activeTask,
                Map.of(ItemID.COINS, 100, ItemID.ROPE, 1),
                Map.of(ItemID.BRONZE_AXE, 1),
                Map.of());
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.SPADE, 1, ItemID.COINS, 500));

        BankTabItemPlan plan = BankTabItemPlan.fromSnapshot(fixture.session.getViewSnapshot());

        assertEquals(
                List.of(ItemID.COINS, ItemID.BRONZE_AXE),
                plan.getCarriedItems().stream().map(BankTabItemEntry::getItemId).collect(Collectors.toList()));
        assertEquals(
                List.of(ItemID.SPADE),
                plan.getInBankItems().stream().map(BankTabItemEntry::getItemId).collect(Collectors.toList()));
        assertEquals(
                List.of(ItemID.ROPE),
                plan.getMissingItems().stream().map(BankTabItemEntry::getItemId).collect(Collectors.toList()));
        assertTrue(plan.hasBankableMissingItems());

        BankTabItemEntry ropeEntry = plan.getMissingItems().get(0);
        assertEquals(BankTabItemStatus.MISSING, ropeEntry.getStatus());
        assertEquals(1L, ropeEntry.getCarriedQuantity());
        assertEquals(0, ropeEntry.getBankQuantity());
        assertEquals(1L, ropeEntry.getOwnedQuantity());
        assertEquals(1L, ropeEntry.getMissingQuantity());
    }

    @Test
    void fromSnapshot_noItemsInBankToWithdraw_reportsNoBankableMissingItems() {
        TaskDefinition activeTask = task("no-bankable")
                .recommendedItems(List.of(
                        new ItemRequirement(ItemID.COINS, 50, "Coins"),
                        new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                .steps(List.of(StepDefinition.builder(StepType.NOTE, "Head out").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(
                activeTask,
                Map.of(ItemID.COINS, 50),
                Map.of(),
                Map.of());
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.COINS, 200));

        BankTabItemPlan plan = BankTabItemPlan.fromSnapshot(fixture.session.getViewSnapshot());

        assertEquals(1, plan.getCarriedItems().size());
        assertTrue(plan.getInBankItems().isEmpty());
        assertEquals(1, plan.getMissingItems().size());
        assertFalse(plan.hasBankableMissingItems());
    }

    @Test
    void fromSnapshot_canonicalizerMapsVariantIds_deduplicatesUnderCanonicalId() {
        TaskDefinition activeTask = task("canonical-glory")
                .recommendedItems(List.of(new ItemRequirement(ItemID.AMULET_OF_GLORY_4, 2, "Amulet of glory")))
                .teleportItemIds(Set.of(ItemID.AMULET_OF_GLORY_3))
                .steps(List.of(
                        StepDefinition.builder(StepType.NOTE, "Bring glory")
                                .items(List.of(new ItemRequirement(ItemID.AMULET_OF_GLORY_3, 1)))
                                .build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(activeTask);
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.AMULET_OF_GLORY_4, 1));

        BankTabItemPlan plan = BankTabItemPlan.fromSnapshot(
                fixture.session.getViewSnapshot(),
                rawItemId -> rawItemId == ItemID.AMULET_OF_GLORY_3 ? ItemID.AMULET_OF_GLORY_4 : rawItemId);

        assertEquals(1, plan.getAllItems().size());
        BankTabItemEntry entry = plan.getAllItems().get(0);
        assertEquals(ItemID.AMULET_OF_GLORY_4, entry.getItemId());
        assertEquals(2, entry.getRequiredQuantity());
        assertEquals(Optional.of("Amulet of glory"), entry.getLabel());
        assertEquals(BankTabItemStatus.IN_BANK, entry.getStatus());
        assertEquals(Set.of(ItemID.AMULET_OF_GLORY_4), plan.getMatchingItemIds());
    }

    @Test
    void fromSnapshot_offlineOrCompletedRoute_returnsEmptyPlan() {
        SessionViewSnapshot offlineSnapshot = new SessionViewSnapshot(
                SessionPhase.OFFLINE,
                Optional.empty(),
                AccountState.builder().build());

        BankTabItemPlan offlinePlan = BankTabItemPlan.fromSnapshot(offlineSnapshot);

        assertTrue(offlinePlan.isEmpty());
        assertEquals("", offlinePlan.getActiveTaskTitle());
        assertTrue(offlinePlan.getMatchingItemIds().isEmpty());
        assertFalse(offlinePlan.hasBankableMissingItems());

        TaskDefinition activeTask = task("done-task")
                .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 10, "Coins")))
                .steps(List.of(StepDefinition.builder(StepType.NOTE, "Done").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(activeTask);
        fixture.publishInitialSnapshot();
        fixture.session.markTaskCompleted("done-task");

        BankTabItemPlan completedPlan = BankTabItemPlan.fromSnapshot(fixture.session.getViewSnapshot());

        assertTrue(completedPlan.isEmpty());
        assertEquals("", completedPlan.getActiveTaskTitle());
        assertFalse(completedPlan.hasBankableMissingItems());
    }
}
