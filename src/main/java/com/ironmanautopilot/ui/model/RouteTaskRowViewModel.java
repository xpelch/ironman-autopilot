package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.engine.RouteTaskEntry;
import com.ironmanautopilot.engine.RouteTaskStatus;
import com.ironmanautopilot.state.AccountState;
import java.util.Optional;
import lombok.Value;

@Value
public class RouteTaskRowViewModel {
    String taskId;
    String title;
    Optional<String> wikiUrl;
    RouteTaskStatus status;
    boolean manuallyCompleted;
    boolean skipped;
    boolean active;

    RouteTaskRowViewModel(RouteTaskEntry entry, AccountState state, Optional<String> activeTaskId) {
        taskId = entry.getTask().getId();
        title = entry.getTask().getTitle();
        wikiUrl = entry.getTask().getWikiUrl();
        status = entry.getStatus();
        manuallyCompleted = state.isManuallyCompleted(taskId);
        skipped = state.isSkipped(taskId);
        active = activeTaskId.filter(taskId::equals).isPresent();
    }
}
