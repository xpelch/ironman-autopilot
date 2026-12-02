package com.ironmanautopilot.state;

import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public final class TaskOverrideState {
    private static final TaskOverrideState EMPTY = new TaskOverrideState(Set.of(), Set.of());

    private final Set<String> manualCompletedTaskIds;
    private final Set<String> skippedTaskIds;

    public TaskOverrideState(Set<String> manualCompletedTaskIds, Set<String> skippedTaskIds) {
        this.manualCompletedTaskIds = Set.copyOf(manualCompletedTaskIds);
        this.skippedTaskIds = Set.copyOf(skippedTaskIds);

        if (this.manualCompletedTaskIds.stream().anyMatch(String::isBlank)
            || this.skippedTaskIds.stream().anyMatch(String::isBlank)) {
            throw new IllegalArgumentException("Task override IDs must be non-blank");
        }
    }

    public static TaskOverrideState empty() {
        return EMPTY;
    }
}
