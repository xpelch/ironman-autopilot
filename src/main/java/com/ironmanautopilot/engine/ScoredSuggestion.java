package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.TaskDefinition;
import java.util.List;
import java.util.Objects;
import lombok.Builder;
import lombok.Getter;

@Getter
public final class ScoredSuggestion {
    private final TaskDefinition task;
    private final List<Requirement> missingPrerequisites;
    private final int downstreamUnlockScore;
    private final int downstreamUnlockCount;
    private final int bankReadinessBonus;
    private final int routeProximityBonus;
    private final boolean nextInRoute;

    ScoredSuggestion(TaskDefinition task, List<Requirement> missingPrerequisites, Bonuses bonuses) {
        this.task = Objects.requireNonNull(task, "task");
        this.missingPrerequisites = List.copyOf(missingPrerequisites);
        downstreamUnlockScore = bonuses.downstreamUnlockScore;
        downstreamUnlockCount = bonuses.downstreamUnlockCount;
        bankReadinessBonus = bonuses.bankReadinessBonus;
        routeProximityBonus = bonuses.routeProximityBonus;
        nextInRoute = bonuses.nextInRoute;
    }

    public SuggestionReadiness getReadiness() {
        return missingPrerequisites.isEmpty() ? SuggestionReadiness.READY_NOW : SuggestionReadiness.ALMOST_READY;
    }

    public int getImpactScore() {
        return task.getImpactWeight();
    }

    public int getTotalScore() {
        long totalScore = (long) getImpactScore() + downstreamUnlockScore + bankReadinessBonus + routeProximityBonus;
        return (int) Math.min(totalScore, Integer.MAX_VALUE);
    }

    @Builder
    static final class Bonuses {
        private final int downstreamUnlockScore;
        private final int downstreamUnlockCount;
        private final int bankReadinessBonus;
        private final int routeProximityBonus;
        private final boolean nextInRoute;
    }
}
