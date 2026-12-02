package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.TaskDefinition;
import java.util.List;
import java.util.Objects;
import lombok.Getter;

@Getter
public final class ScoredSuggestion {
    static final int FIRST_ROUTE_TASK_BONUS = 20;

    private final TaskDefinition task;
    private final List<Requirement> missingPrerequisites;
    private final int downstreamUnlockScore;
    private final int bankReadinessBonus;
    private final int routeProximityBonus;

    ScoredSuggestion(TaskDefinition task, List<Requirement> missingPrerequisites, Bonuses bonuses) {
        this.task = Objects.requireNonNull(task, "task");
        this.missingPrerequisites = List.copyOf(missingPrerequisites);
        downstreamUnlockScore = bonuses.downstreamUnlockScore;
        bankReadinessBonus = bonuses.bankReadinessBonus;
        routeProximityBonus = bonuses.routeProximityBonus;
    }

    public SuggestionReadiness getReadiness() {
        return missingPrerequisites.isEmpty() ? SuggestionReadiness.READY_NOW : SuggestionReadiness.ALMOST_READY;
    }

    public int getImpactScore() {
        return task.getImpactWeight();
    }

    public boolean isNextInRoute() {
        return routeProximityBonus == FIRST_ROUTE_TASK_BONUS;
    }

    public int getTotalScore() {
        long totalScore = (long) getImpactScore() + downstreamUnlockScore + bankReadinessBonus + routeProximityBonus;
        return (int) Math.min(totalScore, Integer.MAX_VALUE);
    }

    static final class Bonuses {
        private final int downstreamUnlockScore;
        private final int bankReadinessBonus;
        private final int routeProximityBonus;

        Bonuses(int downstreamUnlockScore, int bankReadinessBonus, int routeProximityBonus) {
            this.downstreamUnlockScore = downstreamUnlockScore;
            this.bankReadinessBonus = bankReadinessBonus;
            this.routeProximityBonus = routeProximityBonus;
        }
    }
}
