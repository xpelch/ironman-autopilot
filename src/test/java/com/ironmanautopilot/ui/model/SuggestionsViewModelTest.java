package com.ironmanautopilot.ui.model;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.engine.SuggestionFilter;
import com.ironmanautopilot.engine.SuggestionReadiness;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource;

final class SuggestionsViewModelTest {
    private static final String ROUTE_ID = "route";
    private static final String WATERFALL_ID = "waterfall";
    private static final String TRAINING_ID = "training";
    private static final String UNLOCK_ID = "unlock";

    @ParameterizedTest
    @CsvSource({",,0", "QUEST,,1", ",15,1", "QUEST,15,2"})
    void getActiveDrawerFilterCount_categoryAndDuration_countsOnlyNarrowedSelections(
        TaskCategory category, Integer minutes, int expectedCount) {
        SuggestionsFilterState filters = SuggestionsFilterState.builder()
            .category(Optional.ofNullable(category))
            .maxEstimatedMinutes(Optional.ofNullable(minutes))
            .includeAlmostReady(false)
            .build();

        assertEquals(expectedCount, filters.getActiveDrawerFilterCount());
        assertEquals(expectedCount > 0, filters.hasAnyActiveFilter());
    }

    @Test
    void toEngineFilter_selectedMoodAndDrawerOptions_preservesAllFilters() {
        Set<TaskTag> selectedTags = new HashSet<>(Set.of(TaskTag.QUICK_WIN, TaskTag.AFK));
        SuggestionsFilterState filters = SuggestionsFilterState.builder()
            .build()
            .withSelectedTags(selectedTags)
            .withCategory(Optional.of(TaskCategory.QUEST))
            .withMaxEstimatedMinutes(Optional.of(15))
            .withIncludeAlmostReady(false);
        selectedTags.clear();

        SuggestionFilter filter = filters.toEngineFilter(Optional.of(ROUTE_ID));

        assertEquals(Set.of(TaskTag.QUICK_WIN, TaskTag.AFK), filter.getRequiredTags());
        assertEquals(Set.of(TaskCategory.QUEST), filter.getCategories());
        assertEquals(Optional.of(15), filter.getMaxEstimatedMinutes());
        assertEquals(Optional.of(ROUTE_ID), filter.getActiveRouteId());
        assertFalse(filter.isIncludeAlmostReady());
        assertEquals(2, filters.getActiveDrawerFilterCount());
    }

    @Test
    void maxEstimatedMinutes_negative_throwsAtBuilderBoundary() {
        assertThrows(IllegalArgumentException.class, () -> SuggestionsFilterState.builder().maxEstimatedMinutes(-1));
    }

    @Test
    void from_readyTask_explainsScoreAndRankingBonuses() {
        SuggestionsFilterState filters = SuggestionsFilterState.builder()
            .category(TaskCategory.QUEST)
            .selectedTags(Set.of(TaskTag.QUICK_WIN))
            .build();

        SuggestionsViewModel suggestions = suggestions(filters, Optional.empty());

        assertEquals(1, suggestions.getCards().size());
        assertEquals(1, suggestions.getReadyCount());
        SuggestionCardViewModel card = suggestions.getCards().get(0);
        assertEquals(WATERFALL_ID, card.getTaskId());
        assertEquals(SuggestionReadiness.READY_NOW, card.getReadiness());
        assertEquals(140, card.getTotalScore());
        assertEquals("Impact 95 + Unlocks 10 + Items 15 + Route 20 = 140", card.getScoreTooltip());
        assertEquals("Next in route · Items owned · +1 unlock", card.getReasonSummary());
        assertTrue(card.getMissingPrerequisiteText().isEmpty());
        assertFalse(card.isCurrentlyFocused());
    }

    @Test
    void from_readyTasks_explainsLaterRoutePositionPluralUnlocksAndImpactFallback() {
        TaskDefinition first = task("first").build();
        TaskDefinition unlocker = task("unlocker").build();
        TaskDefinition firstUnlock = task("first-unlock")
            .prerequisites(new TaskCompletedRequirement(unlocker.getId())).build();
        TaskDefinition secondUnlock = task("second-unlock")
            .prerequisites(new TaskCompletedRequirement(unlocker.getId())).build();
        TaskDefinition standalone = task("standalone").impactWeight(42).build();
        GuideCatalog catalog = GuideCatalog.of(
            List.of(first, unlocker, firstUnlock, secondUnlock, standalone),
            List.of(route(ROUTE_ID, first.getId(), unlocker.getId())));
        AccountState state = AccountState.builder().build();

        SuggestionsViewModel suggestions = suggestions(
            catalog, state, SuggestionsFilterState.builder().build(), Optional.empty());

        Map<String, String> reasons = suggestions.getCards().stream().collect(Collectors.toMap(
            SuggestionCardViewModel::getTaskId, SuggestionCardViewModel::getReasonSummary));
        assertEquals("In route · +2 unlocks", reasons.get(unlocker.getId()));
        assertEquals("Impact 42", reasons.get(standalone.getId()));
    }

    @Test
    void from_almostReadyTask_showsFormattedMissingSkill() {
        SuggestionsFilterState filters = SuggestionsFilterState.builder().category(TaskCategory.SKILL).build();

        SuggestionsViewModel suggestions = suggestions(filters, Optional.empty());

        assertEquals(0, suggestions.getReadyCount());
        SuggestionCardViewModel card = suggestions.getCards().get(0);
        assertEquals(TRAINING_ID, card.getTaskId());
        assertEquals(SuggestionReadiness.ALMOST_READY, card.getReadiness());
        assertEquals(Optional.of("Thieving 5 (now 3)"), card.getMissingPrerequisiteText());
    }

    @Test
    void from_focusedTask_marksOnlyThePinnedSuggestionFocused() {
        SuggestionsFilterState filters = SuggestionsFilterState.builder().build();

        SuggestionsViewModel suggestions = suggestions(filters, Optional.of(TRAINING_ID));

        assertEquals(3, suggestions.getCards().size());
        assertEquals(1, suggestions.getReadyCount());
        assertEquals(List.of(TRAINING_ID), suggestions.getCards().stream()
            .filter(SuggestionCardViewModel::isCurrentlyFocused)
            .map(SuggestionCardViewModel::getTaskId)
            .collect(Collectors.toList()));
    }

    @Test
    void from_almostReadyExcluded_returnsEmptyMatchingResults() {
        SuggestionsFilterState filters = SuggestionsFilterState.builder()
            .category(TaskCategory.SKILL)
            .includeAlmostReady(false)
            .build();

        SuggestionsViewModel suggestions = suggestions(filters, Optional.empty());

        assertTrue(suggestions.getCards().isEmpty());
        assertFalse(suggestions.isAllCatalogTasksCompleted());
        assertEquals(0, suggestions.getReadyCount());
    }

    @ParameterizedTest
    @EnumSource(value = SessionPhase.class, names = {"OFFLINE", "SYNCING"})
    void from_unsyncedAccount_showsNoSuggestions(SessionPhase phase) {
        GuideCatalog catalog = catalog();
        SessionViewSnapshot view = new SessionViewSnapshot(
            phase, Optional.empty(), AccountState.builder().build());

        SuggestionsViewModel suggestions = SuggestionsViewModel.from(
            catalog,
            new SuggestionEngine(catalog, new RequirementEvaluator(catalog)),
            new SuggestionsRequest(view, SuggestionsFilterState.builder().build()));

        assertFalse(suggestions.isAllCatalogTasksCompleted());
        assertTrue(suggestions.getCards().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"true,false,true", "false,false,false", "false,true,false"})
    void from_emptyResults_distinguishesCompletedBlockedAndSkippedTasks(
        boolean completed, boolean skipped, boolean allCompleted) {
        TaskDefinition blocked = task("blocked")
            .prerequisites(new AllOfRequirement(List.of(
                new SkillRequirement(Skill.THIEVING, 5), new SkillRequirement(Skill.AGILITY, 5))))
            .build();
        GuideCatalog catalog = GuideCatalog.of(List.of(blocked), List.of(route(ROUTE_ID, blocked.getId())));
        AccountState state = AccountState.builder()
            .manualCompletedTaskIds(completed ? Set.of(blocked.getId()) : Set.of())
            .skippedTaskIds(skipped ? Set.of(blocked.getId()) : Set.of())
            .build();

        SuggestionsViewModel suggestions = suggestions(
            catalog, state, SuggestionsFilterState.builder().build(), Optional.empty());

        assertTrue(suggestions.getCards().isEmpty());
        assertEquals(allCompleted, suggestions.isAllCatalogTasksCompleted());
    }

    @ParameterizedTest
    @EnumSource(UndoActionType.class)
    void getBannerText_taskAction_usesActionVerbAndTaskTitle(UndoActionType type) {
        UndoAction action = new UndoAction(type, WATERFALL_ID, "Waterfall Quest");

        assertEquals(
            type == UndoActionType.SKIPPED ? "Skipped Waterfall Quest" : "Completed Waterfall Quest",
            action.getBannerText());
    }

    private static SuggestionsViewModel suggestions(SuggestionsFilterState filters, Optional<String> focusedTaskId) {
        AccountState state = AccountState.builder()
            .bankItems(Map.of(ItemID.COINS, 100))
            .lastBankSyncEpochMs(1)
            .skillLevels(Map.of(Skill.THIEVING, 3))
            .build();
        return suggestions(catalog(), state, filters, focusedTaskId);
    }

    private static SuggestionsViewModel suggestions(
        GuideCatalog catalog, AccountState state, SuggestionsFilterState filters, Optional<String> focusedTaskId) {
        RequirementEvaluator evaluator = new RequirementEvaluator(catalog);
        AutopilotRequest.Builder request = AutopilotRequest.builder(ROUTE_ID, state);
        focusedTaskId.ifPresent(request::focusedTaskId);
        SessionViewSnapshot view = new SessionViewSnapshot(
            SessionPhase.SYNCED,
            Optional.of(new AutopilotEngine(catalog, evaluator).evaluate(request.build())),
            state);

        return SuggestionsViewModel.from(
            catalog,
            new SuggestionEngine(catalog, evaluator),
            new SuggestionsRequest(view, filters));
    }

    private static GuideCatalog catalog() {
        TaskDefinition waterfall = task(WATERFALL_ID, TaskCategory.QUEST)
            .tags(Set.of(TaskTag.QUICK_WIN, TaskTag.MILESTONE))
            .estimatedMinutes(10)
            .impactWeight(95)
            .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 100)))
            .build();
        TaskDefinition training = task(TRAINING_ID, TaskCategory.SKILL)
            .tags(Set.of(TaskTag.AFK))
            .estimatedMinutes(30)
            .prerequisites(new SkillRequirement(Skill.THIEVING, 5))
            .build();
        TaskDefinition unlock = task(UNLOCK_ID)
            .prerequisites(new TaskCompletedRequirement(WATERFALL_ID))
            .build();

        return GuideCatalog.of(
            List.of(waterfall, training, unlock),
            List.of(route(ROUTE_ID, WATERFALL_ID, UNLOCK_ID, TRAINING_ID)));
    }
}
