package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.ScoredSuggestion;
import com.ironmanautopilot.engine.SuggestionReadiness;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.Value;

@Value
public class SuggestionCardViewModel {
    String taskId;
    String title;
    TaskCategory category;
    int estimatedMinutes;
    SuggestionReadiness readiness;
    int totalScore;
    String scoreTooltip;
    String reasonSummary;
    Optional<String> missingPrerequisiteText;
    boolean currentlyFocused;

    SuggestionCardViewModel(ScoredSuggestion suggestion, GuideCatalog catalog, SessionViewSnapshot view) {
        TaskDefinition task = suggestion.getTask();

        taskId = task.getId();
        title = task.getTitle();
        category = task.getCategory();
        estimatedMinutes = task.getEstimatedMinutes();
        readiness = suggestion.getReadiness();
        totalScore = suggestion.getTotalScore();
        scoreTooltip = formatScore(suggestion);
        reasonSummary = readiness == SuggestionReadiness.READY_NOW ? formatReasons(suggestion) : "";
        missingPrerequisiteText = suggestion.getMissingPrerequisites().stream()
            .findFirst()
            .map(requirement -> RequirementFormatter.format(requirement, catalog, view.getAccountState()).getText());
        currentlyFocused = view.getAutopilotSnapshot()
            .filter(AutopilotSnapshot::isUsingFocusedTask)
            .flatMap(AutopilotSnapshot::getActiveTask)
            .filter(active -> active.getId().equals(taskId))
            .isPresent();
    }

    private static String formatScore(ScoredSuggestion suggestion) {
        return "Impact " + suggestion.getImpactScore()
            + " + Unlocks " + suggestion.getDownstreamUnlockScore()
            + " + Items " + suggestion.getBankReadinessBonus()
            + " + Route " + suggestion.getRouteProximityBonus()
            + " = " + suggestion.getTotalScore();
    }

    private static String formatReasons(ScoredSuggestion suggestion) {
        List<String> reasons = new ArrayList<>();

        if (suggestion.isNextInRoute()) {
            reasons.add("Next in route");
        } else if (suggestion.getRouteProximityBonus() > 0) {
            reasons.add("In route");
        }
        if (suggestion.getBankReadinessBonus() > 0) {
            reasons.add("Items owned");
        }

        int unlockCount = suggestion.getDownstreamUnlockCount();
        if (unlockCount > 0) {
            reasons.add("+" + unlockCount + (unlockCount == 1 ? " unlock" : " unlocks"));
        }

        return reasons.isEmpty() ? "Impact " + suggestion.getImpactScore() : String.join(" · ", reasons);
    }
}
