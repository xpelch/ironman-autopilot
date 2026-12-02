package com.ironmanautopilot.model;

import lombok.Getter;

@Getter
public final class VarpRequirement implements Requirement {
    private final int varpId;
    private final int minValue;

    public VarpRequirement(int varpId, int minValue) {
        this.varpId = varpId;
        this.minValue = minValue;
    }

    @Override
    public RequirementType getType() {
        return RequirementType.VARP;
    }
}
