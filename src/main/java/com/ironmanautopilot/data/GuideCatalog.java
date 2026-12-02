package com.ironmanautopilot.data;

import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;
import net.runelite.api.Quest;

public final class GuideCatalog {
    private final Map<String, TaskDefinition> tasksById;
    private final Map<String, RouteDefinition> routesById;
    @Getter
    private final List<TaskDefinition> allTasks;
    @Getter
    private final List<RouteDefinition> allRoutes;
    @Getter
    private final Set<Integer> referencedVarbitIds;
    @Getter
    private final Set<Integer> referencedVarpIds;
    @Getter
    private final Set<Quest> referencedQuests;
    @Getter
    private final Set<Integer> referencedNpcIds;
    @Getter
    private final Set<Integer> referencedObjectIds;
    private final Map<String, Integer> downstreamUnlockCounts;

    private GuideCatalog(List<TaskDefinition> tasks, List<RouteDefinition> routes) {
        allTasks = List.copyOf(tasks);
        allRoutes = List.copyOf(routes);
        tasksById = allTasks.stream()
            .collect(Collectors.toUnmodifiableMap(TaskDefinition::getId, Function.identity()));
        routesById = allRoutes.stream()
            .collect(Collectors.toUnmodifiableMap(RouteDefinition::getId, Function.identity()));

        referencedVarbitIds = allRequirements()
            .filter(VarbitRequirement.class::isInstance)
            .map(VarbitRequirement.class::cast)
            .map(VarbitRequirement::getVarbitId)
            .collect(Collectors.toUnmodifiableSet());
        referencedVarpIds = allRequirements()
            .filter(VarpRequirement.class::isInstance)
            .map(VarpRequirement.class::cast)
            .map(VarpRequirement::getVarpId)
            .collect(Collectors.toUnmodifiableSet());
        referencedQuests = indexReferencedQuests();
        referencedNpcIds = allSteps()
            .flatMap(step -> step.getNpcIds().stream())
            .collect(Collectors.toUnmodifiableSet());
        referencedObjectIds = allSteps()
            .flatMap(step -> step.getObjectIds().stream())
            .collect(Collectors.toUnmodifiableSet());
        downstreamUnlockCounts = countDownstreamUnlocks();
    }

    public static GuideCatalog of(List<TaskDefinition> tasks, List<RouteDefinition> routes) {
        List<TaskDefinition> taskSnapshot = List.copyOf(tasks);
        List<RouteDefinition> routeSnapshot = List.copyOf(routes);
        GuideValidationResult validation = GuideValidator.validate(taskSnapshot, routeSnapshot);

        if (!validation.isValid()) {
            throw new GuideDataException("Invalid guide data:\n" + String.join("\n", validation.getErrors()));
        }

        return new GuideCatalog(taskSnapshot, routeSnapshot);
    }

    public Optional<TaskDefinition> findTask(String taskId) {
        return Optional.ofNullable(tasksById.get(taskId));
    }

    public TaskDefinition getTask(String taskId) {
        return findTask(taskId).orElseThrow(() -> new NoSuchElementException("Unknown task ID '" + taskId + "'"));
    }

    public Optional<RouteDefinition> findRoute(String routeId) {
        return Optional.ofNullable(routesById.get(routeId));
    }

    /** Counts distinct direct and transitive dependents linked through task prerequisites. */
    public Map<String, Integer> getDownstreamUnlockCounts() {
        return downstreamUnlockCounts;
    }

    private Stream<Requirement> allRequirements() {
        return allTasks.stream()
            .flatMap(task -> Stream.of(task.getPrerequisites(), task.getCompletion()))
            .flatMap(root -> GuideRequirements.flatten(root).stream());
    }

    private Stream<StepDefinition> allSteps() {
        return allTasks.stream().flatMap(task -> task.getSteps().stream());
    }

    private Set<Quest> indexReferencedQuests() {
        Stream<Quest> requirementQuests = allRequirements()
            .filter(QuestRequirement.class::isInstance)
            .map(QuestRequirement.class::cast)
            .map(QuestRequirement::getQuest);
        Stream<Quest> stepQuests = allSteps()
            .filter(step -> step.getType() == StepType.DO_QUEST)
            .flatMap(step -> step.getQuest().stream());

        return Stream.concat(requirementQuests, stepQuests).collect(Collectors.toUnmodifiableSet());
    }

    private Map<String, Integer> countDownstreamUnlocks() {
        Map<String, Set<String>> prerequisitesByTask = new LinkedHashMap<>();
        allTasks.forEach(task -> prerequisitesByTask.put(
            task.getId(),
            GuideRequirements.taskDependencies(task.getPrerequisites())));

        Map<String, Set<String>> dependentsByTask = GuideRequirements.dependentsByTask(prerequisitesByTask);

        return allTasks.stream().collect(Collectors.toUnmodifiableMap(
            TaskDefinition::getId,
            task -> countReachableTasks(dependentsByTask.get(task.getId()), dependentsByTask)));
    }

    private static int countReachableTasks(Set<String> directDependents, Map<String, Set<String>> dependentsByTask) {
        Set<String> reached = new HashSet<>(directDependents);
        Deque<String> pending = new ArrayDeque<>(directDependents);

        while (!pending.isEmpty()) {
            String taskId = pending.removeFirst();

            for (String dependent : dependentsByTask.get(taskId)) {
                if (reached.add(dependent)) {
                    pending.add(dependent);
                }
            }
        }

        return reached.size();
    }
}
