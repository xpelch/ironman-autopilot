package com.ironmanautopilot.model;

import java.util.List;
import lombok.Getter;

@Getter
public final class AnyOfRequirement implements Requirement {
    private final List<Requirement> conditions;

    public AnyOfRequirement(List<Requirement> conditions) {
        this.conditions = List.copyOf(conditions);
    }

    @Override
    public RequirementType getType() {
        return RequirementType.ANY_OF;
    }
}
