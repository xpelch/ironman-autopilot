package com.ironmanautopilot.data;

import com.ironmanautopilot.model.AllQuestsRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class GuideRequirements {
    private GuideRequirements() {
    }

    static Stream<Requirement> roots(TaskDefinition task) {
        return Stream.concat(
            Stream.of(task.getPrerequisites(), task.getCompletion()),
            task.getSteps().stream().map(StepDefinition::getCompletion).flatMap(Optional::stream));
    }

    static List<Requirement> flatten(Requirement root) {
        List<Requirement> requirements = new ArrayList<>();
        Deque<Requirement> pending = new ArrayDeque<>();
        pending.add(root);

        while (!pending.isEmpty()) {
            Requirement requirement = pending.removeFirst();
            requirements.add(requirement);
            pending.addAll(requirement.getConditions());
        }

        return requirements;
    }

    static Set<String> taskDependencies(Requirement root) {
        return flatten(root).stream()
            .filter(TaskCompletedRequirement.class::isInstance)
            .map(TaskCompletedRequirement.class::cast)
            .map(TaskCompletedRequirement::getTaskId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    static Stream<Integer> varbitIds(Requirement requirement) {
        if (requirement instanceof VarbitRequirement) {
            return Stream.of(((VarbitRequirement) requirement).getVarbitId());
        }
        if (requirement instanceof AllQuestsRequirement) {
            return ((AllQuestsRequirement) requirement).getVarbitIds().stream();
        }
        return Stream.empty();
    }

    static Map<String, Set<String>> dependentsByTask(Map<String, Set<String>> dependenciesByTask) {
        Map<String, Set<String>> dependentsByTask = new LinkedHashMap<>();
        dependenciesByTask.keySet().forEach(taskId -> dependentsByTask.put(taskId, new LinkedHashSet<>()));

        dependenciesByTask.forEach((taskId, dependencies) -> {
            for (String dependency : dependencies) {
                dependentsByTask.get(dependency).add(taskId);
            }
        });

        return dependentsByTask;
    }
}
