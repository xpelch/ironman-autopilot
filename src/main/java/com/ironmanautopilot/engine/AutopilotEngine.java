package com.ironmanautopilot.engine;

import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.model.ItemRequirement;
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
    private final GuideRepository repository;
    private final RequirementEvaluator evaluator;

    public AutopilotEngine(GuideRepository repository, RequirementEvaluator evaluator) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    public AutopilotSnapshot evaluate(AutopilotRequest request) {
        Objects.requireNonNull(request, "request");
        RouteDefinition route =
            repository.findRoute(request.getRouteId())
                .orElseThrow(() -> new NoSuchElementException("Unknown route ID '" + request.getRouteId() + "'"));
        AccountState state = request.getAccountState();
        RequirementEvaluator.Evaluation evaluation = evaluator.forState(state);

        Optional<TaskDefinition> focusedTask =
            request.getFocusedTaskId().flatMap(repository::findTask).filter(task -> !evaluation.isTaskCompleted(task));
        Optional<TaskDefinition> activeTask = focusedTask.or(() -> findNextTask(route, evaluation));
        List<RouteTaskEntry> routeEntries = buildRouteEntries(route, activeTask, evaluation);
        AutopilotSnapshot.Builder snapshot =
            new AutopilotSnapshot.Builder(route, routeEntries, activeTask).usingFocusedTask(focusedTask.isPresent());

        if (activeTask.isPresent()) {
            TaskDefinition task = activeTask.get();
            int stepIndex = findActiveStepIndex(task.getSteps(), request.getManualStepOffset(), state);
            snapshot.activeStepIndex(stepIndex).missingItems(findMissingItems(requiredItems(task, stepIndex), state));
        }

        return snapshot.build();
    }

    private Optional<TaskDefinition> findNextTask(RouteDefinition route, RequirementEvaluator.Evaluation evaluation) {
        return route.getOrderedTaskIds()
            .stream()
            .map(repository::getTask)
            .filter(evaluation::isTaskPending)
            .findFirst();
    }

    private List<RouteTaskEntry> buildRouteEntries(
        RouteDefinition route, Optional<TaskDefinition> activeTask, RequirementEvaluator.Evaluation evaluation) {
        Optional<String> activeTaskId = activeTask.map(TaskDefinition::getId);
        return route.getChapters()
            .stream()
            .flatMap(chapter -> chapter.getTaskIds().stream().map(taskId -> {
                TaskDefinition task = repository.getTask(taskId);
                return new RouteTaskEntry(task, chapter, getStatus(task, activeTaskId, evaluation));
            }))
            .collect(Collectors.toUnmodifiableList());
    }

    private static RouteTaskStatus getStatus(
        TaskDefinition task, Optional<String> activeTaskId, RequirementEvaluator.Evaluation evaluation) {
        if (evaluation.isTaskCompleted(task)) {
            return RouteTaskStatus.COMPLETED;
        }
        if (evaluation.isTaskSkipped(task)) {
            return RouteTaskStatus.SKIPPED;
        }
        boolean active = activeTaskId.filter(task.getId()::equals).isPresent();
        return active ? RouteTaskStatus.ACTIVE : RouteTaskStatus.UPCOMING;
    }

    private static int findActiveStepIndex(List<StepDefinition> steps, int manualStepOffset, AccountState state) {
        if (steps.isEmpty()) {
            return AutopilotSnapshot.NO_ACTIVE_STEP;
        }

        int startIndex = Math.min(manualStepOffset, steps.size() - 1);
        for (int index = startIndex; index < steps.size(); index++) {
            if (!isStepCompleted(steps.get(index), state)) {
                return index;
            }
        }

        // The task can still require manual completion after its last step finishes.
        return AutopilotSnapshot.NO_ACTIVE_STEP;
    }

    private static boolean isStepCompleted(StepDefinition step, AccountState state) {
        switch (step.getType()) {
            case WITHDRAW_BANK:
                return step.getItems().stream().allMatch(
                    item -> ownedOnPersonQuantity(state, item.getItemId()) >= item.getQuantity());
            case BUY_SHOP:
                return step.getItems().stream().allMatch(
                    item -> state.getOwnedQuantity(item.getItemId()) >= item.getQuantity());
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
        return isWithinRadius(playerLocation.get(), destination.get(), step.getRadius());
    }

    private static boolean isWithinRadius(WorldLocation location, WorldLocation destination, int radius) {
        return location.getPlane() == destination.getPlane() && location.distanceTo(destination) <= radius;
    }

    private static List<ItemRequirement> requiredItems(TaskDefinition task, int activeStepIndex) {
        if (activeStepIndex != AutopilotSnapshot.NO_ACTIVE_STEP) {
            StepDefinition step = task.getSteps().get(activeStepIndex);
            if (step.getType() == StepType.WITHDRAW_BANK) {
                return step.getItems();
            }
        }
        return task.getRecommendedItems();
    }

    private static List<MissingItem> findMissingItems(List<ItemRequirement> requirements, AccountState state) {
        List<MissingItem> missing = new ArrayList<>();
        for (ItemRequirement requirement : requirements) {
            int itemId = requirement.getItemId();
            long onPerson = ownedOnPersonQuantity(state, itemId);
            if (onPerson < requirement.getQuantity()) {
                missing.add(new MissingItem(requirement, (int) onPerson, state.getBankQuantity(itemId)));
            }
        }
        return missing;
    }

    private static long ownedOnPersonQuantity(AccountState state, int itemId) {
        return (long) state.getInventoryQuantity(itemId) + state.getEquipmentQuantity(itemId);
    }
}
