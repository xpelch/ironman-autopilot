package com.ironmanautopilot.engine;

import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public final class TaskStepCursor {
    private final String taskId;
    private final int stepIndex;

    public TaskStepCursor(String taskId, int stepIndex) {
        this.taskId = Objects.requireNonNull(taskId, "taskId");

        if (stepIndex < 0) {
            throw new IllegalArgumentException("Step index must be non-negative");
        }

        this.stepIndex = stepIndex;
    }
}
