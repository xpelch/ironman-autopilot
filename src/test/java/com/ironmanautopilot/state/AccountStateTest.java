package com.ironmanautopilot.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.WorldLocation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.jupiter.api.Test;

public final class AccountStateTest {
    private static final int COINS = ItemID.COINS;

    @Test
    void build_emptyBuilder_usesSnapshotDefaults() {
        AccountState.Builder builder = AccountState.builder();

        AccountState state = builder.build();

        assertEquals(1, state.getSkillLevel(Skill.HITPOINTS));
        assertEquals(0, state.getSkillExperience(Skill.MINING));
        assertEquals(QuestState.NOT_STARTED, state.getQuestState(Quest.WATERFALL_QUEST));
        assertEquals(0, state.getVarbit(123));
        assertEquals(0, state.getVarp(456));
        assertEquals(0, state.getInventoryQuantity(COINS));
        assertEquals(0, state.getEquipmentQuantity(COINS));
        assertEquals(0, state.getBankQuantity(COINS));
        assertEquals(0, state.getOwnedQuantity(COINS));
        assertEquals(0, state.getLastBankSyncEpochMs());
        assertFalse(state.hasBankSnapshot());
        assertFalse(state.isManuallyCompleted("waterfall"));
        assertFalse(state.isSkipped("waterfall"));
        assertEquals(Optional.empty(), state.getPlayerLocation());
    }

    @Test
    void build_populatedBuilder_exposesSnapshotValues() {
        WorldLocation location = new WorldLocation(3200, 3200, 1);
        AccountState.Builder builder = AccountState.builder()
            .skillLevels(Map.of(Skill.MINING, 30))
            .skillExperience(Map.of(Skill.MINING, 13_363))
            .questStates(Map.of(Quest.WATERFALL_QUEST, QuestState.FINISHED))
            .varbits(Map.of(123, 7))
            .varps(Map.of(456, 12))
            .inventoryItems(Map.of(COINS, 5))
            .equipmentItems(Map.of(COINS, 2))
            .bankItems(Map.of(COINS, 1_000))
            .lastBankSyncEpochMs(10)
            .manualCompletedTaskIds(Set.of("waterfall"))
            .skippedTaskIds(Set.of("cloak"))
            .playerLocation(location);

        AccountState state = builder.build();

        assertEquals(30, state.getSkillLevel(Skill.MINING));
        assertEquals(13_363, state.getSkillExperience(Skill.MINING));
        assertEquals(QuestState.FINISHED, state.getQuestState(Quest.WATERFALL_QUEST));
        assertEquals(7, state.getVarbit(123));
        assertEquals(12, state.getVarp(456));
        assertEquals(5, state.getInventoryQuantity(COINS));
        assertEquals(2, state.getEquipmentQuantity(COINS));
        assertEquals(1_000, state.getBankQuantity(COINS));
        assertEquals(1_007, state.getOwnedQuantity(COINS));
        assertEquals(10, state.getLastBankSyncEpochMs());
        assertTrue(state.hasBankSnapshot());
        assertTrue(state.isManuallyCompleted("waterfall"));
        assertTrue(state.isSkipped("cloak"));
        assertEquals(Optional.of(location), state.getPlayerLocation());
    }

    @Test
    void build_sourceCollectionsChange_preservesSnapshot() {
        Map<Integer, Integer> inventory = new HashMap<>(Map.of(COINS, 5));
        Set<String> skippedTasks = new HashSet<>(Set.of("waterfall"));
        AccountState state = AccountState.builder()
            .inventoryItems(inventory)
            .skippedTaskIds(skippedTasks)
            .build();

        inventory.clear();
        skippedTasks.add("cloak");

        assertEquals(5, state.getInventoryQuantity(COINS));
        assertFalse(state.isSkipped("cloak"));
    }

    @Test
    void hasBankSnapshot_syncedEmptyBank_returnsTrue() {
        AccountState state = AccountState.builder().lastBankSyncEpochMs(1).build();

        boolean hasBankSnapshot = state.hasBankSnapshot();

        assertTrue(hasBankSnapshot);
    }

    @Test
    void getOwnedQuantity_multipleMaximumStacks_returnsFullQuantity() {
        AccountState state = AccountState.builder()
            .inventoryItems(Map.of(COINS, Integer.MAX_VALUE))
            .bankItems(Map.of(COINS, Integer.MAX_VALUE))
            .build();

        long quantity = state.getOwnedQuantity(COINS);

        assertEquals(2L * Integer.MAX_VALUE, quantity);
    }

    @Test
    void getOnPersonQuantity_maximumInventoryAndEquipmentStacks_returnsFullQuantityWithoutBank() {
        AccountState state = AccountState.builder()
            .inventoryItems(Map.of(COINS, Integer.MAX_VALUE))
            .equipmentItems(Map.of(COINS, Integer.MAX_VALUE))
            .bankItems(Map.of(COINS, 1))
            .build();

        long quantity = state.getOnPersonQuantity(COINS);

        assertEquals(2L * Integer.MAX_VALUE, quantity);
    }

    @Test
    void lastBankSyncEpochMs_negativeTimestamp_rejectsValue() {
        AccountState.Builder builder = AccountState.builder();

        assertThrows(IllegalArgumentException.class, () -> builder.lastBankSyncEpochMs(-1));
    }
}
