package com.ironmanautopilot.engine;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

public final class SuggestionEngine {
    private static final int ALMOST_READY_MISSING_COUNT = 1;
    private static final int DOWNSTREAM_UNLOCK_WEIGHT = 10;
    private static final int BANK_READINESS_BONUS = 15;
    private static final int FIRST_ROUTE_TASK_BONUS = 20;
    private static final int ROUTE_TASK_BONUS_DECREMENT = 4;
    private static final Comparator<ScoredSuggestion> RANKING =
        Comparator.comparing(ScoredSuggestion::getReadiness)
            .thenComparing(Comparator.comparingInt(ScoredSuggestion::getTotalScore).reversed())
            .thenComparingInt(suggestion -> suggestion.getTask().getEstimatedMinutes())
            .thenComparing(suggestion -> suggestion.getTask().getId());

    private final GuideCatalog catalog;
    private final RequirementEvaluator evaluator;

    public SuggestionEngine(GuideCatalog catalog, RequirementEvaluator evaluator) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.evaluator = Objects.requireNonNull(evaluator, "evaluator");
    }

    public List<ScoredSuggestion> suggest(AccountState state, SuggestionFilter filter) {
        Objects.requireNonNull(filter, "filter");

        RequirementEvaluator.Evaluation evaluation = evaluator.forState(state);
        Optional<RouteDefinition> activeRoute = filter.getActiveRouteId().flatMap(catalog::findRoute);
        Map<String, Integer> routeProximityBonuses =
            activeRoute.map(route -> getRouteProximityBonuses(route, evaluation)).orElseGet(Map::of);

        List<ScoredSuggestion> suggestions = new ArrayList<>();

        for (TaskDefinition task : catalog.getAllTasks()) {
            if (!matchesFilter(task, filter) || !evaluation.isTaskPending(task)) {
                continue;
            }

            RequirementEvaluation prerequisites = evaluation.evaluate(task.getPrerequisites());

            if (isEligible(prerequisites, filter)) {
                int routeBonus = routeProximityBonuses.getOrDefault(task.getId(), 0);
                suggestions.add(new ScoredSuggestion(
                    task,
                    prerequisites.getMissingRequirements(),
                    score(task, state, routeBonus)));
            }
        }

        return suggestions.stream()
            .sorted(RANKING)
            .limit(filter.getMaxResults())
            .collect(Collectors.toUnmodifiableList());
    }

    private static boolean isEligible(RequirementEvaluation prerequisites, SuggestionFilter filter) {
        return prerequisites.isSatisfied()
            || (filter.isIncludeAlmostReady() && prerequisites.getMissingCount() == ALMOST_READY_MISSING_COUNT);
    }

    private static boolean matchesFilter(TaskDefinition task, SuggestionFilter filter) {
        return task.getTags().containsAll(filter.getRequiredTags())
            && (filter.getCategories().isEmpty() || filter.getCategories().contains(task.getCategory()))
            && filter.getMaxEstimatedMinutes().map(limit -> task.getEstimatedMinutes() <= limit).orElse(true);
    }

    private ScoredSuggestion.Bonuses score(TaskDefinition task, AccountState state, int routeProximityBonus) {
        int downstreamUnlockCount = catalog.getDownstreamUnlockCounts().getOrDefault(task.getId(), 0);
        int downstreamUnlockScore =
            (int) Math.min((long) downstreamUnlockCount * DOWNSTREAM_UNLOCK_WEIGHT, Integer.MAX_VALUE);
        int bankReadinessBonus = ownsRecommendedItems(task, state) ? BANK_READINESS_BONUS : 0;

        return new ScoredSuggestion.Bonuses(downstreamUnlockScore, bankReadinessBonus, routeProximityBonus);
    }

    private static boolean ownsRecommendedItems(TaskDefinition task, AccountState state) {
        return !task.getRecommendedItems().isEmpty()
            && task.getRecommendedItems().stream().allMatch(
                item -> state.hasOwnedQuantity(item.getItemId(), item.getQuantity()));
    }

    private Map<String, Integer> getRouteProximityBonuses(
        RouteDefinition route, RequirementEvaluator.Evaluation evaluation) {
        Map<String, Integer> bonuses = new HashMap<>();
        int bonus = FIRST_ROUTE_TASK_BONUS;

        for (String taskId : route.getOrderedTaskIds()) {
            if (bonus == 0) {
                break;
            }
            if (evaluation.isTaskPending(catalog.getTask(taskId))) {
                bonuses.put(taskId, bonus);
                bonus = Math.max(0, bonus - ROUTE_TASK_BONUS_DECREMENT);
            }
        }
        return bonuses;
    }
}
