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
        return evaluate(state, filter).getSuggestions();
    }

    public SuggestionResult evaluate(AccountState state, SuggestionFilter filter) {
        Objects.requireNonNull(filter, "filter");

        RequirementEvaluator.Evaluation evaluation = evaluator.forState(state);
        Optional<RouteDefinition> activeRoute = filter.getActiveRouteId().flatMap(catalog::findRoute);
        Map<String, RouteProximity> routeProximities =
            activeRoute.map(route -> getRouteProximities(route, evaluation)).orElseGet(Map::of);

        List<ScoredSuggestion> suggestions = new ArrayList<>();
        boolean allTasksCompleted = true;

        for (TaskDefinition task : catalog.getAllTasks()) {
            if (evaluation.isTaskCompleted(task)) {
                continue;
            }
            allTasksCompleted = false;

            if (!matchesFilter(task, filter) || evaluation.isTaskSkipped(task)) {
                continue;
            }

            RequirementEvaluation prerequisites = evaluation.evaluate(task.getPrerequisites());

            if (isEligible(prerequisites, filter)) {
                suggestions.add(new ScoredSuggestion(
                    task,
                    prerequisites.getMissingRequirements(),
                    score(task, state, routeProximities.getOrDefault(task.getId(), RouteProximity.OFF_ROUTE))));
            }
        }

        List<ScoredSuggestion> rankedSuggestions = suggestions.stream()
            .sorted(RANKING)
            .limit(filter.getMaxResults())
            .collect(Collectors.toList());
        return new SuggestionResult(rankedSuggestions, allTasksCompleted);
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

    private ScoredSuggestion.Bonuses score(TaskDefinition task, AccountState state, RouteProximity routeProximity) {
        int downstreamUnlockCount = catalog.getDownstreamUnlockCounts().getOrDefault(task.getId(), 0);
        int downstreamUnlockScore =
            (int) Math.min((long) downstreamUnlockCount * DOWNSTREAM_UNLOCK_WEIGHT, Integer.MAX_VALUE);
        int bankReadinessBonus = ownsRecommendedItems(task, state) ? BANK_READINESS_BONUS : 0;

        return ScoredSuggestion.Bonuses.builder()
            .downstreamUnlockScore(downstreamUnlockScore)
            .downstreamUnlockCount(downstreamUnlockCount)
            .bankReadinessBonus(bankReadinessBonus)
            .routeProximityBonus(routeProximity.bonus)
            .nextInRoute(routeProximity.nextInRoute)
            .build();
    }

    private static boolean ownsRecommendedItems(TaskDefinition task, AccountState state) {
        return !task.getRecommendedItems().isEmpty()
            && task.getRecommendedItems().stream().allMatch(
                item -> state.hasOwnedQuantity(item.getItemId(), item.getQuantity()));
    }

    private Map<String, RouteProximity> getRouteProximities(
        RouteDefinition route, RequirementEvaluator.Evaluation evaluation) {
        Map<String, RouteProximity> proximities = new HashMap<>();
        int bonus = FIRST_ROUTE_TASK_BONUS;
        boolean nextInRoute = true;

        for (String taskId : route.getOrderedTaskIds()) {
            if (bonus == 0) {
                break;
            }
            if (evaluation.isTaskPending(catalog.getTask(taskId))) {
                proximities.put(taskId, new RouteProximity(bonus, nextInRoute));
                nextInRoute = false;
                bonus = Math.max(0, bonus - ROUTE_TASK_BONUS_DECREMENT);
            }
        }
        return proximities;
    }

    private static final class RouteProximity {
        private static final RouteProximity OFF_ROUTE = new RouteProximity(0, false);

        private final int bonus;
        private final boolean nextInRoute;

        private RouteProximity(int bonus, boolean nextInRoute) {
            this.bonus = bonus;
            this.nextInRoute = nextInRoute;
        }
    }
}
