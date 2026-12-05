package com.ironmanautopilot.data;

import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class GuideValidator {
    private static final int MIN_SKILL_LEVEL = 1;
    private static final int MAX_SKILL_LEVEL = 99;
    private static final String WIKI_URL_PREFIX = "https://oldschool.runescape.wiki/w/";

    private GuideValidator() {
    }

    public static GuideValidationResult validate(List<TaskDefinition> tasks, List<RouteDefinition> routes) {
        List<String> errors = new ArrayList<>();
        Map<String, TaskDefinition> tasksById = validateTasks(tasks, errors);

        validateRoutes(routes, tasksById.keySet(), errors);
        validateDependencies(tasksById, errors);

        return new GuideValidationResult(errors);
    }

    private static Map<String, TaskDefinition> validateTasks(List<TaskDefinition> tasks, List<String> errors) {
        Map<String, TaskDefinition> tasksById = new LinkedHashMap<>();

        for (TaskDefinition task : tasks) {
            check(!task.getId().isBlank(), "Task ID must not be blank", errors);

            TaskDefinition existing = tasksById.putIfAbsent(task.getId(), task);
            check(existing == null, "Duplicate task ID: " + task.getId(), errors);

            validateTask(task, errors);
        }

        return tasksById;
    }

    private static void validateTask(TaskDefinition task, List<String> errors) {
        String context = "Task '" + task.getId() + "': ";

        check(!task.getTitle().isBlank(), context + "title must not be blank", errors);
        check(task.getTeleportItemIds().stream().allMatch(itemId -> itemId > 0), context + "teleportItemIds must be positive", errors);
        task.getSummary().ifPresent(summary -> check(!summary.isBlank(), context + "summary must not be blank", errors));
        task.getWikiUrl().ifPresent(url -> check(isWikiUrl(url), context + "wikiUrl must reference an OSRS Wiki page", errors));
        check(task.getEstimatedMinutes() >= 0, context + "estimatedMinutes must be non-negative", errors);
        check(task.getImpactWeight() >= 0, context + "impactWeight must be non-negative", errors);

        validateRequirement(task.getPrerequisites(), context + "prerequisites: ", errors);
        validateRequirement(task.getCompletion(), context + "completion: ", errors);
        check(
            !task.isRepeatable() || !requiresManualCompletion(task.getCompletion()),
            context + "repeatable task completion must be satisfiable from game state",
            errors);

        List<StepDefinition> steps = task.getSteps();

        for (int index = 0; index < steps.size(); index++) {
            validateStep(steps.get(index), context + "step " + (index + 1) + ": ", errors);
        }
    }

    static boolean isWikiUrl(String url) {
        if (!url.startsWith(WIKI_URL_PREFIX)
                || url.codePoints().anyMatch(character -> Character.isWhitespace(character) || Character.isSpaceChar(character))) {
            return false;
        }

        try {
            URI parsed = new URI(url);
            String path = parsed.getRawPath();
            return "https".equals(parsed.getScheme())
                && "oldschool.runescape.wiki".equals(parsed.getHost())
                && path != null
                && path.startsWith("/w/")
                && path.length() > "/w/".length();
        } catch (URISyntaxException exception) {
            return false;
        }
    }

    private static boolean requiresManualCompletion(Requirement requirement) {
        switch (requirement.getType()) {
            case MANUAL:
                return true;
            case ALL_OF:
                return requirement.getConditions().stream().anyMatch(GuideValidator::requiresManualCompletion);
            case ANY_OF:
                return requirement.getConditions().stream().allMatch(GuideValidator::requiresManualCompletion);
            default:
                return false;
        }
    }

    private static void validateRequirement(Requirement root, String context, List<String> errors) {
        for (Requirement requirement : GuideRequirements.flatten(root)) {
            validateRequirementValue(requirement, context, errors);
        }
    }

    private static void validateRequirementValue(Requirement requirement, String context, List<String> errors) {
        switch (requirement.getType()) {
            case SKILL:
                int level = ((SkillRequirement) requirement).getLevel();
                checkSkillLevel(level, context + "level", errors);
                break;
            case VARBIT:
                VarbitRequirement varbit = (VarbitRequirement) requirement;
                check(
                    varbit.getVarbitId() >= 0,
                    context + "varbitId must be non-negative",
                    errors);
                Integer maxValue = varbit.getMaxValue();
                check(
                    maxValue == null || maxValue >= varbit.getMinValue(),
                    context + "maxValue must be greater than or equal to minValue",
                    errors);
                break;
            case VARP:
                check(
                    ((VarpRequirement) requirement).getVarpId() >= 0,
                    context + "varpId must be non-negative",
                    errors);
                break;
            case ANY_OF:
                check(
                    !requirement.getConditions().isEmpty(),
                    context + "ANY_OF requires at least one condition",
                    errors);
                break;
            case ITEM_INVENTORY:
            case ITEM_BANK:
            case ITEM_OWNED:
            case QUEST:
            case ALL_QUESTS:
            case COMBAT_LEVEL:
            case COMBINED_SKILL:
            case TASK_COMPLETED:
            case ALL_OF:
            case MANUAL:
                break;
            default:
                errors.add(context + "Unsupported requirement type '" + requirement.getType() + "'");
        }
    }

    private static void validateStep(StepDefinition step, String context, List<String> errors) {
        step.getCompletion().ifPresent(requirement -> validateRequirement(requirement, context + "completion: ", errors));
        check(!step.getDescription().isBlank(), context + "description must not be blank", errors);
        check(step.getTeleportItemIds().stream().allMatch(itemId -> itemId > 0), context + "teleportItemIds must be positive", errors);
        check(step.getTips().stream().noneMatch(String::isBlank), context + "tips must not contain blank strings", errors);
        check(step.getRadius() >= 0, context + "radius must be non-negative", errors);
        check(step.getNpcIds().stream().allMatch(npcId -> npcId >= 0), context + "npcIds must be non-negative", errors);
        check(
            step.getObjectIds().stream().allMatch(objectId -> objectId >= 0),
            context + "objectIds must be non-negative",
            errors);

        switch (step.getType()) {
            case GO_TO:
                check(step.getWorldPoint().isPresent(), context + "GO_TO requires worldPoint", errors);
                break;
            case TALK_TO_NPC:
                check(!step.getNpcIds().isEmpty(), context + "TALK_TO_NPC requires npcIds", errors);
                break;
            case INTERACT_OBJECT:
                check(!step.getObjectIds().isEmpty(), context + "INTERACT_OBJECT requires objectIds", errors);
                break;
            case WITHDRAW_BANK:
                check(!step.getItems().isEmpty(), context + "WITHDRAW_BANK requires items", errors);
                break;
            case BUY_SHOP:
                check(!step.getNpcIds().isEmpty(), context + "BUY_SHOP requires npcIds", errors);
                check(!step.getItems().isEmpty(), context + "BUY_SHOP requires items", errors);
                break;
            case DO_QUEST:
                check(step.getQuest().isPresent(), context + "DO_QUEST requires quest", errors);
                break;
            case SKILL_UNTIL:
                check(step.getSkill().isPresent(), context + "SKILL_UNTIL requires skill", errors);
                checkSkillLevel(step.getTargetLevel(), context + "targetLevel", errors);
                break;
            case NOTE:
                break;
            default:
                errors.add(context + "Unsupported step type '" + step.getType() + "'");
        }
    }

    private static void checkSkillLevel(int level, String context, List<String> errors) {
        check(
            level >= MIN_SKILL_LEVEL && level <= MAX_SKILL_LEVEL,
            context + " must be between " + MIN_SKILL_LEVEL + " and " + MAX_SKILL_LEVEL,
            errors);
    }

    private static void validateRoutes(List<RouteDefinition> routes, Set<String> taskIds, List<String> errors) {
        Set<String> routeIds = new HashSet<>();

        for (RouteDefinition route : routes) {
            String context = "Route '" + route.getId() + "': ";

            check(!route.getId().isBlank(), "Route ID must not be blank", errors);
            check(routeIds.add(route.getId()), "Duplicate route ID: " + route.getId(), errors);
            check(!route.getName().isBlank(), context + "name must not be blank", errors);
            check(!route.getChapters().isEmpty(), context + "requires at least one chapter", errors);

            validateChapters(route, taskIds, errors);
        }
    }

    private static void validateChapters(RouteDefinition route, Set<String> taskIds, List<String> errors) {
        Set<String> chapterIds = new HashSet<>();
        Set<String> routeTaskIds = new HashSet<>();

        for (ChapterDefinition chapter : route.getChapters()) {
            String context = "Route '" + route.getId() + "', chapter '" + chapter.getId() + "': ";

            check(!chapter.getId().isBlank(), context + "chapter ID must not be blank", errors);
            check(chapterIds.add(chapter.getId()), context + "duplicate chapter ID", errors);
            check(!chapter.getTitle().isBlank(), context + "title must not be blank", errors);
            check(!chapter.getTaskIds().isEmpty(), context + "requires at least one task", errors);

            for (String taskId : chapter.getTaskIds()) {
                check(
                    !taskId.isBlank() && taskIds.contains(taskId),
                    context + "unknown task ID '" + taskId + "'",
                    errors);
                check(routeTaskIds.add(taskId), context + "duplicate task ID '" + taskId + "'", errors);
            }
        }
    }

    private static void validateDependencies(Map<String, TaskDefinition> tasksById, List<String> errors) {
        Map<String, Set<String>> dependenciesByTask = new LinkedHashMap<>();

        tasksById.forEach((taskId, task) -> dependenciesByTask.put(
            taskId,
            validateTaskDependencies(task, tasksById.keySet(), errors)));

        validateAcyclic(dependenciesByTask, errors);
    }

    private static Set<String> validateTaskDependencies(TaskDefinition task, Set<String> taskIds, List<String> errors) {
        Set<String> dependencies = new LinkedHashSet<>();
        GuideRequirements.roots(task).forEach(root -> dependencies.addAll(GuideRequirements.taskDependencies(root)));
        Set<String> knownDependencies = new LinkedHashSet<>();

        for (String dependency : dependencies) {
            if (dependency.isBlank() || !taskIds.contains(dependency)) {
                errors.add("Task '" + task.getId() + "' requires unknown task ID '" + dependency + "'");
                continue;
            }

            knownDependencies.add(dependency);
        }

        return knownDependencies;
    }

    private static void validateAcyclic(Map<String, Set<String>> dependenciesByTask, List<String> errors) {
        Map<String, Set<String>> dependentsByTask = GuideRequirements.dependentsByTask(dependenciesByTask);
        Map<String, Integer> remainingDependencies = new LinkedHashMap<>();
        Deque<String> ready = new ArrayDeque<>();

        dependenciesByTask.forEach((taskId, dependencies) -> {
            if (dependencies.isEmpty()) {
                ready.add(taskId);
            }
            remainingDependencies.put(taskId, dependencies.size());
        });

        while (!ready.isEmpty()) {
            String taskId = ready.removeFirst();
            remainingDependencies.remove(taskId);

            for (String dependent : dependentsByTask.get(taskId)) {
                int pending = remainingDependencies.compute(dependent, (key, count) -> count - 1);

                if (pending == 0) {
                    ready.add(dependent);
                }
            }
        }

        check(
            remainingDependencies.isEmpty(),
            "Task dependency cycle blocks: " + String.join(", ", remainingDependencies.keySet()),
            errors);
    }

    private static void check(boolean valid, String error, List<String> errors) {
        if (!valid) {
            errors.add(error);
        }
    }
}
