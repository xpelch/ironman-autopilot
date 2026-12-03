package com.ironmanautopilot.model;

import lombok.Getter;

@Getter
public final class VarbitRequirement implements Requirement {
    private final int varbitId;
    private final int minValue;
    private final Integer maxValue;

    public VarbitRequirement(int varbitId, int minValue) {
        this(varbitId, minValue, null);
    }

    public VarbitRequirement(int varbitId, int minValue, Integer maxValue) {
        this.varbitId = varbitId;
        this.minValue = minValue;
        this.maxValue = maxValue;
    }

    @Override
    public RequirementType getType() {
        return RequirementType.VARBIT;
    }
}
