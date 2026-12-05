package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;

@Getter
public final class AutopilotSnapshot {
    static final int NO_ACTIVE_STEP = -1;

    private final RouteDefinition route;
    private final List<RouteTaskEntry> routeEntries;
    private final int completedCount;
    private final int skippedCount;
    private final Optional<TaskDefinition> activeTask;
    private final boolean usingFocusedTask;
    private final Optional<StepDefinition> activeStep;
    private final int activeStepIndex;
    private final boolean guidanceYieldedToQuestHelper;

    /** Feed this cursor into the next request. The task's step count marks the end. */
    private final Optional<TaskStepCursor> nextStepCursor;
    private final List<MissingItem> missingItems;

    @Getter(AccessLevel.NONE)
    private final MissingItemIndex missingItemIndex;

    private AutopilotSnapshot(Builder builder) {
        route = builder.route;
        routeEntries = List.copyOf(builder.routeEntries);
        completedCount = countEntries(RouteTaskStatus.COMPLETED);
        skippedCount = countEntries(RouteTaskStatus.SKIPPED);
        activeTask = builder.activeTask;
        usingFocusedTask = builder.usingFocusedTask;
        activeStepIndex = builder.activeStepIndex;
        guidanceYieldedToQuestHelper = builder.guidanceYieldedToQuestHelper;
        activeStep = activeTask.filter(task -> activeStepIndex != NO_ACTIVE_STEP)
            .map(task -> task.getSteps().get(activeStepIndex));
        nextStepCursor = activeTask.map(task -> new TaskStepCursor(
            task.getId(),
            activeStepIndex == NO_ACTIVE_STEP ? task.getSteps().size() : activeStepIndex));
        missingItems = List.copyOf(builder.missingItems);
        missingItemIndex = new MissingItemIndex(missingItems);
    }

    public int getTotalCount() {
        return routeEntries.size();
    }

    public Optional<MissingItem> findMissingItem(int itemId) {
        return missingItemIndex.find(itemId);
    }

    public List<ItemRequirement> getRequiredItems() {
        return activeTask.map(task -> requiredItems(task, activeStepIndex)).orElseGet(List::of);
    }

    static List<ItemRequirement> requiredItems(TaskDefinition task, int activeStepIndex) {
        if (activeStepIndex != NO_ACTIVE_STEP) {
            StepDefinition step = task.getSteps().get(activeStepIndex);

            if (step.getType() == StepType.WITHDRAW_BANK) {
                return step.getItems();
            }
        }

        return task.getRecommendedItems();
    }

    public boolean isRouteCompleted() {
        return completedCount + skippedCount == getTotalCount();
    }

    public Optional<WorldLocation> getNavigationTarget() {
        return guidanceYieldedToQuestHelper ? Optional.empty() : activeStep.flatMap(StepDefinition::getWorldPoint);
    }

    public Set<Integer> getHighlightNpcIds() {
        return guidanceYieldedToQuestHelper ? Set.of() : activeStep.map(StepDefinition::getNpcIds).orElseGet(Set::of);
    }

    public Set<Integer> getHighlightObjectIds() {
        return guidanceYieldedToQuestHelper ? Set.of() : activeStep.map(StepDefinition::getObjectIds).orElseGet(Set::of);
    }

    private int countEntries(RouteTaskStatus status) {
        return (int) routeEntries.stream().filter(entry -> entry.getStatus() == status).count();
    }

    static final class Builder {
        private final RouteDefinition route;
        private final List<RouteTaskEntry> routeEntries;
        private final Optional<TaskDefinition> activeTask;
        private boolean usingFocusedTask;
        private boolean guidanceYieldedToQuestHelper;
        private int activeStepIndex = NO_ACTIVE_STEP;
        private List<MissingItem> missingItems = List.of();

        Builder(RouteDefinition route, List<RouteTaskEntry> routeEntries, Optional<TaskDefinition> activeTask) {
            this.route = Objects.requireNonNull(route, "route");
            this.routeEntries = Objects.requireNonNull(routeEntries, "routeEntries");
            this.activeTask = Objects.requireNonNull(activeTask, "activeTask");
        }

        Builder usingFocusedTask(boolean usingFocusedTask) {
            this.usingFocusedTask = usingFocusedTask;
            return this;
        }

        Builder activeStepIndex(int activeStepIndex) {
            this.activeStepIndex = activeStepIndex;
            return this;
        }

        Builder guidanceYieldedToQuestHelper(boolean guidanceYieldedToQuestHelper) {
            this.guidanceYieldedToQuestHelper = guidanceYieldedToQuestHelper;
            return this;
        }

        Builder missingItems(List<MissingItem> missingItems) {
            this.missingItems = Objects.requireNonNull(missingItems, "missingItems");
            return this;
        }

        AutopilotSnapshot build() {
            return new AutopilotSnapshot(this);
        }
    }
}
