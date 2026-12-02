package com.ironmanautopilot.model;

public final class ManualRequirement implements Requirement {
    @Override
    public RequirementType getType() {
        return RequirementType.MANUAL;
    }
}
