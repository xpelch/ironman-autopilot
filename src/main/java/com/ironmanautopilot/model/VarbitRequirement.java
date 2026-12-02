package com.ironmanautopilot.model;

import lombok.Getter;

@Getter
public final class VarbitRequirement implements Requirement {
    private final int varbitId;
    private final int minValue;

    public VarbitRequirement(int varbitId, int minValue) {
        this.varbitId = varbitId;
        this.minValue = minValue;
    }

    @Override
    public RequirementType getType() {
        return RequirementType.VARBIT;
    }
}
