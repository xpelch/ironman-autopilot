package com.ironmanautopilot.state;

import java.util.HashSet;
import java.util.Objects;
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

    public TaskOverrideState markCompleted(String taskId) {
        Set<String> completed = addTaskId(manualCompletedTaskIds, taskId);
        return completed == manualCompletedTaskIds ? this : new TaskOverrideState(completed, skippedTaskIds);
    }

    public TaskOverrideState unmarkCompleted(String taskId) {
        Set<String> completed = removeTaskId(manualCompletedTaskIds, taskId);
        return completed == manualCompletedTaskIds ? this : new TaskOverrideState(completed, skippedTaskIds);
    }

    public TaskOverrideState skip(String taskId) {
        Set<String> skipped = addTaskId(skippedTaskIds, taskId);
        return skipped == skippedTaskIds ? this : new TaskOverrideState(manualCompletedTaskIds, skipped);
    }

    public TaskOverrideState unskip(String taskId) {
        Set<String> skipped = removeTaskId(skippedTaskIds, taskId);
        return skipped == skippedTaskIds ? this : new TaskOverrideState(manualCompletedTaskIds, skipped);
    }

    public TaskOverrideState resetSkipped() {
        return skippedTaskIds.isEmpty() ? this : new TaskOverrideState(manualCompletedTaskIds, Set.of());
    }

    private static Set<String> addTaskId(Set<String> taskIds, String taskId) {
        if (taskIds.contains(Objects.requireNonNull(taskId, "taskId"))) {
            return taskIds;
        }

        Set<String> updated = new HashSet<>(taskIds);
        updated.add(taskId);
        return updated;
    }

    private static Set<String> removeTaskId(Set<String> taskIds, String taskId) {
        if (!taskIds.contains(Objects.requireNonNull(taskId, "taskId"))) {
            return taskIds;
        }

        Set<String> updated = new HashSet<>(taskIds);
        updated.remove(taskId);
        return updated;
    }
}
