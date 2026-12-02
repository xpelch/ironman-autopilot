package com.ironmanautopilot.model;

import java.util.Objects;
import lombok.Getter;

@Getter
public final class TaskCompletedRequirement implements Requirement {
    private final String taskId;

    public TaskCompletedRequirement(String taskId) {
        this.taskId = Objects.requireNonNull(taskId, "taskId");
    }

    @Override
    public RequirementType getType() {
        return RequirementType.TASK_COMPLETED;
    }
}
