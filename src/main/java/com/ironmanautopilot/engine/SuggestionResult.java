package com.ironmanautopilot.engine;

import java.util.List;
import lombok.Value;

@Value
public class SuggestionResult {
    List<ScoredSuggestion> suggestions;
    boolean allTasksCompleted;

    public SuggestionResult(List<ScoredSuggestion> suggestions, boolean allTasksCompleted) {
        this.suggestions = List.copyOf(suggestions);
        this.allTasksCompleted = allTasksCompleted;
    }
}
