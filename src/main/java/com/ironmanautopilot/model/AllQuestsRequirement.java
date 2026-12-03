package com.ironmanautopilot.model;

import java.util.Set;
import java.util.function.IntUnaryOperator;
import net.runelite.api.gameval.VarbitID;

public final class AllQuestsRequirement implements Requirement {
    public Set<Integer> getVarbitIds() {
        return Set.of(VarbitID.QUESTS_TOTAL_COUNT, VarbitID.QUESTS_COMPLETED_COUNT);
    }

    public boolean isSatisfied(IntUnaryOperator varbit) {
        int totalQuests = varbit.applyAsInt(VarbitID.QUESTS_TOTAL_COUNT);
        return totalQuests > 0 && varbit.applyAsInt(VarbitID.QUESTS_COMPLETED_COUNT) == totalQuests;
    }

    @Override
    public RequirementType getType() {
        return RequirementType.ALL_QUESTS;
    }
}
