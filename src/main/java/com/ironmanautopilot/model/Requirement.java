package com.ironmanautopilot.model;

import java.util.List;

public interface Requirement {
    RequirementType getType();

    default List<Requirement> getConditions() {
        return List.of();
    }
}
