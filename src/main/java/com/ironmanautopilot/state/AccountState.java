package com.ironmanautopilot.state;

import com.ironmanautopilot.model.WorldLocation;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.Getter;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

public final class AccountState {
    private final Map<Skill, Integer> skillLevels;
    private final Map<Skill, Integer> skillExperience;
    private final Map<Quest, QuestState> questStates;
    private final Map<Integer, Integer> varbits;
    private final Map<Integer, Integer> varps;
    private final Map<Integer, Integer> inventoryItems;
    private final Map<Integer, Integer> equipmentItems;
    private final Map<Integer, Integer> bankItems;
    @Getter
    private final long lastBankSyncEpochMs;
    private final Set<String> manualCompletedTaskIds;
    private final Set<String> skippedTaskIds;
    @Getter
    private final Optional<WorldLocation> playerLocation;

    private AccountState(Builder builder) {
        skillLevels = Map.copyOf(builder.skillLevels);
        skillExperience = Map.copyOf(builder.skillExperience);
        questStates = Map.copyOf(builder.questStates);
        varbits = Map.copyOf(builder.varbits);
        varps = Map.copyOf(builder.varps);
        inventoryItems = Map.copyOf(builder.inventoryItems);
        equipmentItems = Map.copyOf(builder.equipmentItems);
        bankItems = Map.copyOf(builder.bankItems);
        lastBankSyncEpochMs = builder.lastBankSyncEpochMs;
        manualCompletedTaskIds = Set.copyOf(builder.manualCompletedTaskIds);
        skippedTaskIds = Set.copyOf(builder.skippedTaskIds);
        playerLocation = builder.playerLocation;
    }

    public static Builder builder() {
        return new Builder();
    }

    public int getSkillLevel(Skill skill) {
        return skillLevels.getOrDefault(skill, 1);
    }

    public int getSkillExperience(Skill skill) {
        return skillExperience.getOrDefault(skill, 0);
    }

    public QuestState getQuestState(Quest quest) {
        return questStates.getOrDefault(quest, QuestState.NOT_STARTED);
    }

    public int getVarbit(int varbitId) {
        return varbits.getOrDefault(varbitId, 0);
    }

    public int getVarp(int varpId) {
        return varps.getOrDefault(varpId, 0);
    }

    public int getInventoryQuantity(int itemId) {
        return inventoryItems.getOrDefault(itemId, 0);
    }

    public int getEquipmentQuantity(int itemId) {
        return equipmentItems.getOrDefault(itemId, 0);
    }

    public int getBankQuantity(int itemId) {
        return bankItems.getOrDefault(itemId, 0);
    }

    public long getOnPersonQuantity(int itemId) {
        return (long) getInventoryQuantity(itemId) + getEquipmentQuantity(itemId);
    }

    public long getOwnedQuantity(int itemId) {
        return getOnPersonQuantity(itemId) + getBankQuantity(itemId);
    }

    public boolean hasInventoryQuantity(int itemId, int quantity) {
        return getInventoryQuantity(itemId) >= quantity;
    }

    public boolean hasBankQuantity(int itemId, int quantity) {
        return getBankQuantity(itemId) >= quantity;
    }

    public boolean hasOnPersonQuantity(int itemId, int quantity) {
        return getOnPersonQuantity(itemId) >= quantity;
    }

    public boolean hasOwnedQuantity(int itemId, int quantity) {
        return getOwnedQuantity(itemId) >= quantity;
    }

    public boolean hasBankSnapshot() {
        return lastBankSyncEpochMs > 0;
    }

    public boolean isManuallyCompleted(String taskId) {
        return manualCompletedTaskIds.contains(taskId);
    }

    public boolean isSkipped(String taskId) {
        return skippedTaskIds.contains(taskId);
    }

    public static final class Builder {
        private Map<Skill, Integer> skillLevels = Map.of();
        private Map<Skill, Integer> skillExperience = Map.of();
        private Map<Quest, QuestState> questStates = Map.of();
        private Map<Integer, Integer> varbits = Map.of();
        private Map<Integer, Integer> varps = Map.of();
        private Map<Integer, Integer> inventoryItems = Map.of();
        private Map<Integer, Integer> equipmentItems = Map.of();
        private Map<Integer, Integer> bankItems = Map.of();
        private long lastBankSyncEpochMs;
        private Set<String> manualCompletedTaskIds = Set.of();
        private Set<String> skippedTaskIds = Set.of();
        private Optional<WorldLocation> playerLocation = Optional.empty();

        private Builder() {
        }

        public Builder skillLevels(Map<Skill, Integer> skillLevels) {
            this.skillLevels = Objects.requireNonNull(skillLevels, "skillLevels");
            return this;
        }

        public Builder skillExperience(Map<Skill, Integer> skillExperience) {
            this.skillExperience = Objects.requireNonNull(skillExperience, "skillExperience");
            return this;
        }

        public Builder questStates(Map<Quest, QuestState> questStates) {
            this.questStates = Objects.requireNonNull(questStates, "questStates");
            return this;
        }

        public Builder varbits(Map<Integer, Integer> varbits) {
            this.varbits = Objects.requireNonNull(varbits, "varbits");
            return this;
        }

        public Builder varps(Map<Integer, Integer> varps) {
            this.varps = Objects.requireNonNull(varps, "varps");
            return this;
        }

        public Builder inventoryItems(Map<Integer, Integer> inventoryItems) {
            this.inventoryItems = Objects.requireNonNull(inventoryItems, "inventoryItems");
            return this;
        }

        public Builder equipmentItems(Map<Integer, Integer> equipmentItems) {
            this.equipmentItems = Objects.requireNonNull(equipmentItems, "equipmentItems");
            return this;
        }

        public Builder bankItems(Map<Integer, Integer> bankItems) {
            this.bankItems = Objects.requireNonNull(bankItems, "bankItems");
            return this;
        }

        public Builder lastBankSyncEpochMs(long lastBankSyncEpochMs) {
            if (lastBankSyncEpochMs < 0) {
                throw new IllegalArgumentException("Bank sync timestamp must be non-negative");
            }

            this.lastBankSyncEpochMs = lastBankSyncEpochMs;
            return this;
        }

        public Builder manualCompletedTaskIds(Set<String> manualCompletedTaskIds) {
            this.manualCompletedTaskIds = Objects.requireNonNull(manualCompletedTaskIds, "manualCompletedTaskIds");
            return this;
        }

        public Builder skippedTaskIds(Set<String> skippedTaskIds) {
            this.skippedTaskIds = Objects.requireNonNull(skippedTaskIds, "skippedTaskIds");
            return this;
        }

        public Builder playerLocation(WorldLocation playerLocation) {
            this.playerLocation = Optional.of(playerLocation);
            return this;
        }

        public AccountState build() {
            return new AccountState(this);
        }
    }
}
