package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.RouteTaskEntry;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Value;

@Value
public class AutopilotPanelState {
    private static final int MAX_PERCENT = 100;

    boolean loggedIn;
    boolean bankSynced;
    String headerBadgeText;
    Optional<String> activeRouteId;
    int completedCount;
    int skippedCount;
    int totalCount;
    int progressPercent;
    boolean usingFocusedTask;
    boolean routeCompleted;
    Optional<ActiveTaskViewModel> activeTask;
    List<ChapterViewModel> chapters;

    private AutopilotPanelState(GuideCatalog catalog, RequirementEvaluator evaluator, SessionViewSnapshot view) {
        loggedIn = view.isLoggedIn();
        AccountState state = view.getAccountState();
        bankSynced = loggedIn && state.hasBankSnapshot();
        Optional<AutopilotSnapshot> snapshot = loggedIn ? view.getAutopilotSnapshot() : Optional.empty();

        activeRouteId = snapshot.map(AutopilotSnapshot::getRoute).map(RouteDefinition::getId);
        completedCount = snapshot.map(AutopilotSnapshot::getCompletedCount).orElse(0);
        skippedCount = snapshot.map(AutopilotSnapshot::getSkippedCount).orElse(0);
        totalCount = snapshot.map(AutopilotSnapshot::getTotalCount).orElse(0);
        progressPercent = totalCount == 0 ? 0 : (int) ((long) completedCount * MAX_PERCENT / totalCount);
        usingFocusedTask = snapshot.map(AutopilotSnapshot::isUsingFocusedTask).orElse(false);
        routeCompleted = snapshot.map(AutopilotSnapshot::isRouteCompleted).orElse(false);
        headerBadgeText = getBadgeText();

        PrerequisiteRows prerequisiteRows = new PrerequisiteRows(catalog, evaluator, state);
        activeTask = snapshot.filter(value -> value.getActiveTask().isPresent())
            .map(value -> new ActiveTaskViewModel(
                value,
                state,
                prerequisiteRows.from(value.getActiveTask().orElseThrow().getPrerequisites())));
        chapters = snapshot.map(value -> buildChapters(value, state)).orElseGet(List::of);
    }

    public static AutopilotPanelState from(
        GuideCatalog catalog,
        RequirementEvaluator evaluator,
        SessionViewSnapshot view) {
        return new AutopilotPanelState(catalog, evaluator, view);
    }

    private String getBadgeText() {
        if (!loggedIn) {
            return "Offline";
        }

        return usingFocusedTask ? "Focus" : completedCount + " / " + totalCount;
    }

    private static List<ChapterViewModel> buildChapters(AutopilotSnapshot snapshot, AccountState state) {
        Optional<String> activeTaskId = snapshot.getActiveTask().map(TaskDefinition::getId);
        Map<String, List<RouteTaskRowViewModel>> rowsByChapter = snapshot.getRouteEntries().stream()
            .collect(Collectors.groupingBy(
                RouteTaskEntry::getChapterId,
                Collectors.mapping(
                    entry -> new RouteTaskRowViewModel(entry, state, activeTaskId),
                    Collectors.toList())));

        return snapshot.getRoute().getChapters().stream()
            .map(chapter -> new ChapterViewModel(chapter, rowsByChapter.getOrDefault(chapter.getId(), List.of())))
            .collect(Collectors.toUnmodifiableList());
    }

    private static final class PrerequisiteRows {
        private final GuideCatalog catalog;
        private final RequirementEvaluator evaluator;
        private final AccountState state;

        private PrerequisiteRows(GuideCatalog catalog, RequirementEvaluator evaluator, AccountState state) {
            this.catalog = catalog;
            this.evaluator = evaluator;
            this.state = state;
        }

        private List<PrerequisiteRow> from(Requirement requirement) {
            return flattenConjunctions(requirement)
                .map(this::buildRow)
                .collect(Collectors.toUnmodifiableList());
        }

        private static Stream<Requirement> flattenConjunctions(Requirement requirement) {
            if (requirement.getType() == RequirementType.ALL_OF) {
                return requirement.getConditions().stream().flatMap(PrerequisiteRows::flattenConjunctions);
            }

            return Stream.of(requirement);
        }

        private PrerequisiteRow buildRow(Requirement requirement) {
            RequirementFormatter.FormattedRequirement formatted = RequirementFormatter.format(
                requirement,
                catalog,
                state);

            return new PrerequisiteRow(
                formatted.getText(),
                evaluator.isSatisfied(requirement, state),
                formatted.getSkillIcon());
        }
    }
}
