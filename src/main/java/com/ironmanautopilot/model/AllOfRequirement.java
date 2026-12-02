package com.ironmanautopilot.model;

import java.util.List;
import lombok.Getter;

@Getter
public final class AllOfRequirement implements Requirement {
    private final List<Requirement> conditions;

    public AllOfRequirement(List<Requirement> conditions) {
        this.conditions = List.copyOf(conditions);
    }

    @Override
    public RequirementType getType() {
        return RequirementType.ALL_OF;
    }
}
