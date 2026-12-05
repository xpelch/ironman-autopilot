package com.ironmanautopilot.engine;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import net.runelite.api.QuestState;

public final class AutopilotEngine {
    private final GuideCatalog catalog;
    private final RequirementEvaluator evaluator;

    public AutopilotEngine(GuideCatalog catalog, RequirementEvaluator evaluator) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    public AutopilotSnapshot evaluate(AutopilotRequest request) {
        Objects.requireNonNull(request, "request");

        RouteDefinition route = catalog.findRoute(request.getRouteId())
            .orElseThrow(() -> new NoSuchElementException("Unknown route ID '" + request.getRouteId() + "'"));
        AccountState state = request.getAccountState();
        RequirementEvaluator.Evaluation evaluation = evaluator.forState(state);

        Optional<TaskDefinition> focusedTask = request.getFocusedTaskId()
            .flatMap(catalog::findTask)
            .filter(task -> !evaluation.isTaskCompleted(task));
        Optional<TaskDefinition> activeTask = focusedTask.or(() -> findNextTask(route, evaluation));
        List<RouteTaskEntry> routeEntries = buildRouteEntries(route, activeTask, evaluation);
        AutopilotSnapshot.Builder snapshot = new AutopilotSnapshot.Builder(route, routeEntries, activeTask)
            .usingFocusedTask(focusedTask.isPresent());

        if (activeTask.isPresent()) {
            TaskDefinition task = activeTask.get();
            int startIndex = request.getStepCursor()
                .filter(cursor -> cursor.getTaskId().equals(task.getId()))
                .map(TaskStepCursor::getStepIndex)
                .orElse(0);
            int stepIndex = findActiveStepIndex(task.getSteps(), startIndex, evaluation);

            snapshot.activeStepIndex(stepIndex)
                .questHandoffMode(questHandoffMode(task, stepIndex, state))
                .missingItems(findMissingItems(AutopilotSnapshot.requiredItems(task, stepIndex), state));
        }

        return snapshot.build();
    }

    private static QuestHandoffMode questHandoffMode(TaskDefinition task, int stepIndex, AccountState state) {
        if (stepIndex == AutopilotSnapshot.NO_ACTIVE_STEP) {
            return QuestHandoffMode.NONE;
        }

        StepDefinition step = task.getSteps().get(stepIndex);
        if (step.getType() != StepType.DO_QUEST) {
            return QuestHandoffMode.NONE;
        }

        boolean hasStart = step.getWorldPoint().isPresent() || step.getLocationHint().isPresent()
            || !step.getNpcIds().isEmpty() || !step.getObjectIds().isEmpty();
        return hasStart && state.getQuestState(step.getQuest().orElseThrow()) == QuestState.NOT_STARTED
            ? QuestHandoffMode.GO_TO_START : QuestHandoffMode.IN_PROGRESS_HANDOFF;
    }

    private Optional<TaskDefinition> findNextTask(RouteDefinition route, RequirementEvaluator.Evaluation evaluation) {
        return route.getOrderedTaskIds()
            .stream()
            .map(catalog::getTask)
            .filter(evaluation::isTaskPending)
            .findFirst();
    }

    private List<RouteTaskEntry> buildRouteEntries(
        RouteDefinition route,
        Optional<TaskDefinition> activeTask,
        RequirementEvaluator.Evaluation evaluation) {
        Optional<String> activeTaskId = activeTask.map(TaskDefinition::getId);

        return route.getChapters()
            .stream()
            .flatMap(chapter -> chapter.getTaskIds().stream().map(taskId -> {
                TaskDefinition task = catalog.getTask(taskId);
                return new RouteTaskEntry(task, chapter, getStatus(task, activeTaskId, evaluation));
            }))
            .collect(Collectors.toUnmodifiableList());
    }

    private static RouteTaskStatus getStatus(
        TaskDefinition task,
        Optional<String> activeTaskId,
        RequirementEvaluator.Evaluation evaluation) {
        if (evaluation.isTaskCompleted(task)) {
            return RouteTaskStatus.COMPLETED;
        }

        if (evaluation.isTaskSkipped(task)) {
            return RouteTaskStatus.SKIPPED;
        }

        boolean active = activeTaskId.filter(task.getId()::equals).isPresent();
        return active ? RouteTaskStatus.ACTIVE : RouteTaskStatus.UPCOMING;
    }

    private static int findActiveStepIndex(
        List<StepDefinition> steps, int startIndex, RequirementEvaluator.Evaluation evaluation) {
        if (steps.isEmpty() || startIndex == steps.size()) {
            return AutopilotSnapshot.NO_ACTIVE_STEP;
        }

        int effectiveStartIndex = Math.min(startIndex, steps.size() - 1);

        for (int index = effectiveStartIndex; index < steps.size(); index++) {
            if (!isStepCompleted(steps.get(index), evaluation)) {
                return index;
            }
        }

        // The task can still require manual completion after its last step finishes.
        return AutopilotSnapshot.NO_ACTIVE_STEP;
    }

    private static boolean isStepCompleted(StepDefinition step, RequirementEvaluator.Evaluation evaluation) {
        Optional<Requirement> completion = step.getCompletion();
        if (completion.isPresent()) {
            return evaluation.isSatisfied(completion.get());
        }

        AccountState state = evaluation.getAccountState();
        switch (step.getType()) {
            case WITHDRAW_BANK:
                return step.getItems().stream().allMatch(
                    item -> state.hasOnPersonQuantity(item.getItemId(), item.getQuantity()));
            case BUY_SHOP:
                return step.getItems().stream().allMatch(
                    item -> state.hasOwnedQuantity(item.getItemId(), item.getQuantity()));
            case DO_QUEST:
                return step.getQuest().filter(quest -> state.getQuestState(quest) == QuestState.FINISHED).isPresent();
            case SKILL_UNTIL:
                return step.getSkill().filter(skill -> state.getSkillLevel(skill) >= step.getTargetLevel()).isPresent();
            case GO_TO:
                return isAtDestination(step, state);
            case TALK_TO_NPC:
            case INTERACT_OBJECT:
            case NOTE:
                return false;
            default:
                throw new IllegalArgumentException("Unsupported step type: " + step.getType());
        }
    }

    private static boolean isAtDestination(StepDefinition step, AccountState state) {
        Optional<WorldLocation> destination = step.getWorldPoint();
        Optional<WorldLocation> playerLocation = state.getPlayerLocation();

        if (destination.isEmpty() || playerLocation.isEmpty()) {
            return false;
        }

        return playerLocation.get().isWithinRadius(destination.get(), step.getRadius());
    }

    private static List<MissingItem> findMissingItems(List<ItemRequirement> requirements, AccountState state) {
        List<MissingItem> missing = new ArrayList<>();

        for (ItemRequirement requirement : requirements) {
            int itemId = requirement.getItemId();
            long onPersonQuantity = state.getOnPersonQuantity(itemId);

            if (onPersonQuantity < requirement.getQuantity()) {
                missing.add(new MissingItem(
                    requirement,
                    (int) onPersonQuantity,
                    state.getBankQuantity(itemId)));
            }
        }

        return missing;
    }
}
