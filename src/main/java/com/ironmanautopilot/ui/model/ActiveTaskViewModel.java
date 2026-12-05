package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.RouteTaskEntry;
import com.ironmanautopilot.engine.RouteTaskStatus;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.Value;

@Value
public class ActiveTaskViewModel {
    String taskId;
    String title;
    Optional<String> summary;
    Optional<String> wikiUrl;
    TaskCategory category;
    int estimatedMinutes;
    int activeStepIndex;
    int completedStepCount;
    int totalStepCount;
    boolean questHelperHandoff;
    List<StepRowViewModel> steps;
    boolean allStepsDone;
    List<ItemChecklistRow> items;
    boolean allItemsReady;
    List<PrerequisiteRow> prerequisites;
    boolean allPrerequisitesMet;
    boolean canAdvanceStep;
    boolean canRewindSteps;
    boolean repeatable;
    Optional<UpNextViewModel> upNext;

    ActiveTaskViewModel(AutopilotSnapshot snapshot, AccountState state, List<PrerequisiteRow> prerequisites) {
        TaskDefinition task = snapshot.getActiveTask().orElseThrow();
        activeStepIndex = snapshot.getActiveStepIndex();

        taskId = task.getId();
        title = task.getTitle();
        summary = task.getSummary();
        wikiUrl = task.getWikiUrl();
        category = task.getCategory();
        estimatedMinutes = task.getEstimatedMinutes();
        totalStepCount = task.getSteps().size();
        completedStepCount = activeStepIndex < 0 ? totalStepCount : activeStepIndex;
        steps = IntStream.range(0, totalStepCount)
            .mapToObj(index -> new StepRowViewModel(index, snapshot, state))
            .collect(Collectors.toUnmodifiableList());
        questHelperHandoff = activeStepIndex >= 0 && steps.get(activeStepIndex).isQuestHelperHandoff();
        allStepsDone = activeStepIndex < 0 && !steps.isEmpty();
        canAdvanceStep = activeStepIndex >= 0 && activeStepIndex < totalStepCount - 1;
        canRewindSteps = activeStepIndex > 0 || allStepsDone;
        repeatable = task.isRepeatable();

        items = snapshot.getRequiredItems().stream()
            .map(requirement -> new ItemChecklistRow(requirement, state))
            .collect(Collectors.toUnmodifiableList());
        allItemsReady = items.stream().allMatch(row -> row.getStatus() == ItemChecklistStatus.ON_PERSON);
        this.prerequisites = List.copyOf(prerequisites);
        allPrerequisitesMet = prerequisites.stream().allMatch(PrerequisiteRow::isSatisfied);
        upNext = findUpNext(snapshot.getRouteEntries(), taskId);
    }

    private static Optional<UpNextViewModel> findUpNext(List<RouteTaskEntry> entries, String activeTaskId) {
        return entries.stream()
            .dropWhile(entry -> !entry.getTask().getId().equals(activeTaskId))
            .skip(1)
            .filter(entry -> entry.getStatus() == RouteTaskStatus.UPCOMING)
            .map(RouteTaskEntry::getTask)
            .map(task -> new UpNextViewModel(task.getId(), task.getTitle(), task.getEstimatedMinutes()))
            .findFirst();
    }
}
