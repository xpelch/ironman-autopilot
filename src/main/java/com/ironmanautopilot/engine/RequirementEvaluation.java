package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.Requirement;
import java.util.List;
import lombok.Getter;

public final class RequirementEvaluation {
    @Getter
    private final List<Requirement> missingRequirements;

    RequirementEvaluation(List<Requirement> missingRequirements) {
        this.missingRequirements = List.copyOf(missingRequirements);
    }

    public boolean isSatisfied() {
        return missingRequirements.isEmpty();
    }

    public int getMissingCount() {
        return missingRequirements.size();
    }
}
