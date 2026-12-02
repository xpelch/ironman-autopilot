package com.ironmanautopilot.engine;

import static com.ironmanautopilot.engine.EngineFixtures.route;
import static com.ironmanautopilot.engine.EngineFixtures.task;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.state.AccountState;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public final class SuggestionEngineTest {
    private static final AccountState EMPTY_STATE = AccountState.builder().build();
    private static final SuggestionFilter DEFAULT_FILTER = SuggestionFilter.builder().build();
    private static final Requirement MINING_PREREQUISITE = new SkillRequirement(Skill.MINING, 10);
    private static final Requirement FISHING_PREREQUISITE = new SkillRequirement(Skill.FISHING, 10);

    @Test
    public void suggest_defaultFilter_returnsOnlyReadyTasks() {
        TaskDefinition ready = task("ready").build();
        TaskDefinition almostReady = task("almost").prerequisites(MINING_PREREQUISITE).build();
        SuggestionEngine engine = engine(List.of(almostReady, ready));

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, DEFAULT_FILTER);

        assertEquals(List.of("ready"), taskIds(suggestions));
        assertEquals(SuggestionReadiness.READY_NOW, suggestions.get(0).getReadiness());
        assertTrue(suggestions.get(0).getMissingPrerequisites().isEmpty());
    }

    @Test
    public void suggest_includeAlmostReady_reportsClosestAlternativeAfterReadyTasks() {
        TaskDefinition ready = task("ready").build();
        Requirement closest = new SkillRequirement(Skill.COOKING, 2);
        Requirement alternatives = new AnyOfRequirement(
            List.of(new AllOfRequirement(List.of(MINING_PREREQUISITE, FISHING_PREREQUISITE)), closest));
        TaskDefinition almost = task("almost").prerequisites(alternatives).impactWeight(100).build();
        SuggestionEngine engine = engine(List.of(almost, ready));
        SuggestionFilter filter = SuggestionFilter.builder().includeAlmostReady(true).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(List.of("ready", "almost"), taskIds(suggestions));
        assertEquals(SuggestionReadiness.ALMOST_READY, suggestions.get(1).getReadiness());
        assertEquals(List.of(closest), suggestions.get(1).getMissingPrerequisites());
    }

    @Test
    public void suggest_completedSkippedOrMultipleMissingPrerequisites_excludesTasks() {
        TaskDefinition manual = task("manually-completed").build();
        TaskDefinition auto = task("auto-completed").completion(MINING_PREREQUISITE).build();
        TaskDefinition skipped = task("skipped").build();
        TaskDefinition blocked = task("blocked")
                                     .prerequisites(new AllOfRequirement(
                                         List.of(FISHING_PREREQUISITE, new SkillRequirement(Skill.COOKING, 2))))
                                     .build();
        TaskDefinition ready = task("ready").build();
        SuggestionEngine engine = engine(List.of(manual, auto, skipped, blocked, ready));
        AccountState state = AccountState.builder()
                                 .manualCompletedTaskIds(Set.of(manual.getId()))
                                 .skillLevels(Map.of(Skill.MINING, 10))
                                 .skippedTaskIds(Set.of(skipped.getId()))
                                 .build();
        SuggestionFilter filter = SuggestionFilter.builder().includeAlmostReady(true).build();

        List<ScoredSuggestion> suggestions = engine.suggest(state, filter);

        assertEquals(List.of("ready"), taskIds(suggestions));
    }

    @Test
    public void suggest_requiredTags_keepsTasksWithEverySelectedTag() {
        Set<TaskTag> selectedTags = Set.of(TaskTag.AFK, TaskTag.QUICK_WIN);
        TaskDefinition matching =
            task("matching").tags(Set.of(TaskTag.AFK, TaskTag.QUICK_WIN, TaskTag.MILESTONE)).build();
        TaskDefinition oneTag = task("one-tag").tags(Set.of(TaskTag.AFK)).build();
        TaskDefinition noTags = task("no-tags").build();
        SuggestionEngine engine = engine(List.of(matching, oneTag, noTags));
        SuggestionFilter filter = SuggestionFilter.builder().requiredTags(selectedTags).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(List.of("matching"), taskIds(suggestions));
    }

    @Test
    public void suggest_categories_keepsTasksWithAnySelectedCategory() {
        TaskDefinition skill = task("skill", TaskCategory.SKILL).build();
        TaskDefinition quest = task("quest", TaskCategory.QUEST).build();
        TaskDefinition shop = task("shop", TaskCategory.SHOP).build();
        SuggestionEngine engine = engine(List.of(skill, quest, shop));
        SuggestionFilter filter =
            SuggestionFilter.builder().categories(Set.of(TaskCategory.QUEST, TaskCategory.SKILL)).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(List.of("quest", "skill"), taskIds(suggestions));
    }

    @Test
    public void suggest_durationLimit_keepsTaskAtLimit() {
        TaskDefinition withinLimit = task("quick").estimatedMinutes(15).build();
        TaskDefinition overLimit = task("slow").estimatedMinutes(16).build();
        SuggestionEngine engine = engine(List.of(overLimit, withinLimit));
        SuggestionFilter filter = SuggestionFilter.builder().maxEstimatedMinutes(15).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(List.of("quick"), taskIds(suggestions));
    }

    @Test
    public void suggest_zeroDurationLimit_keepsZeroMinuteTasks() {
        TaskDefinition instant = task("instant").estimatedMinutes(0).build();
        TaskDefinition minute = task("minute").estimatedMinutes(1).build();
        SuggestionEngine engine = engine(List.of(minute, instant));
        SuggestionFilter filter = SuggestionFilter.builder().maxEstimatedMinutes(0).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(List.of("instant"), taskIds(suggestions));
    }

    @Test
    public void suggest_taskUnlocksTwoOthersAndOwnsItems_exposesScoreBreakdown() {
        ItemRequirement axes = new ItemRequirement(ItemID.BRONZE_AXE, 3);
        TaskDefinition gather = task("gather").impactWeight(25).recommendedItems(List.of(axes)).build();
        TaskDefinition training = task("training").prerequisites(new TaskCompletedRequirement(gather.getId())).build();
        TaskDefinition unlock = task("unlock").prerequisites(new TaskCompletedRequirement(training.getId())).build();
        RouteDefinition route = route("route", gather.getId(), training.getId(), unlock.getId());
        SuggestionEngine engine = engine(List.of(gather, training, unlock), route);
        AccountState state = AccountState.builder()
                                 .inventoryItems(Map.of(ItemID.BRONZE_AXE, 1))
                                 .equipmentItems(Map.of(ItemID.BRONZE_AXE, 1))
                                 .bankItems(Map.of(ItemID.BRONZE_AXE, 1))
                                 .build();
        SuggestionFilter filter = SuggestionFilter.builder().activeRouteId(route.getId()).build();

        List<ScoredSuggestion> suggestions = engine.suggest(state, filter);

        assertEquals(List.of("gather"), taskIds(suggestions));
        ScoredSuggestion suggestion = suggestions.get(0);
        assertEquals(25, suggestion.getImpactScore());
        assertEquals(20, suggestion.getDownstreamUnlockScore());
        assertEquals(15, suggestion.getBankReadinessBonus());
        assertEquals(20, suggestion.getRouteProximityBonus());
        assertEquals(80, suggestion.getTotalScore());
    }

    @Test
    public void suggest_missingOrEmptyRecommendedItems_givesNeitherTaskBankBonus() {
        TaskDefinition empty = task("empty").build();
        TaskDefinition missing = task("missing")
                                     .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 5),
                                         new ItemRequirement(ItemID.BRONZE_AXE, 1)))
                                     .build();
        SuggestionEngine engine = engine(List.of(empty, missing));
        AccountState state = AccountState.builder().bankItems(Map.of(ItemID.COINS, 5)).build();

        List<ScoredSuggestion> suggestions = engine.suggest(state, DEFAULT_FILTER);

        assertEquals(List.of("empty", "missing"), taskIds(suggestions));
        assertEquals(0, suggestions.get(0).getBankReadinessBonus());
        assertEquals(0, suggestions.get(1).getBankReadinessBonus());
    }

    @Test
    public void suggest_routeWithFinishedAndSkippedTasks_distributesBonusByRemainingPosition() {
        List<String> remainingIds = List.of("first", "second", "third", "fourth", "fifth", "sixth", "seventh");
        RouteDefinition route =
            route("route", "completed", "skipped", "first", "second", "third", "fourth", "fifth", "sixth", "seventh");
        List<TaskDefinition> tasks = route.getOrderedTaskIds()
                                         .stream()
                                         .map(EngineFixtures::task)
                                         .map(TaskDefinition.Builder::build)
                                         .collect(Collectors.toList());
        SuggestionEngine engine = engine(tasks, route);
        AccountState state = AccountState.builder()
                                 .manualCompletedTaskIds(Set.of("completed"))
                                 .skippedTaskIds(Set.of("skipped"))
                                 .build();
        SuggestionFilter filter = SuggestionFilter.builder().activeRouteId(route.getId()).build();

        List<ScoredSuggestion> suggestions = engine.suggest(state, filter);

        Map<String, Integer> bonuses = suggestions.stream().collect(
            Collectors.toMap(suggestion -> suggestion.getTask().getId(), ScoredSuggestion::getRouteProximityBonus));
        assertEquals(Set.copyOf(remainingIds), bonuses.keySet());
        assertEquals(
            List.of(20, 16, 12, 8, 4, 0, 0), remainingIds.stream().map(bonuses::get).collect(Collectors.toList()));
    }

    @Test
    public void suggest_taskOutsideActiveRoute_givesNoProximityBonus() {
        RouteDefinition route = route("route", "in-route");
        SuggestionEngine engine = engine(List.of(task("in-route").build(), task("outside").build()), route);
        SuggestionFilter filter = SuggestionFilter.builder().activeRouteId(route.getId()).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(List.of("in-route", "outside"), taskIds(suggestions));
        assertEquals(20, suggestions.get(0).getRouteProximityBonus());
        assertEquals(0, suggestions.get(1).getRouteProximityBonus());
    }

    @Test
    public void suggest_unknownActiveRoute_givesNoProximityBonus() {
        SuggestionEngine engine = engine(List.of(task("task").build()), route("route", "task"));
        SuggestionFilter filter = SuggestionFilter.builder().activeRouteId("unknown").build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(0, suggestions.get(0).getRouteProximityBonus());
    }

    @Test
    public void suggest_equalReadiness_ranksByDescendingScoreThenDurationAndId() {
        TaskDefinition highestScore = task("highest").impactWeight(10).estimatedMinutes(30).build();
        TaskDefinition longer = task("longer").impactWeight(5).estimatedMinutes(20).build();
        TaskDefinition earlierId = task("earlier-id").impactWeight(5).estimatedMinutes(10).build();
        TaskDefinition laterId = task("later-id").impactWeight(5).estimatedMinutes(10).build();
        SuggestionEngine engine = engine(List.of(longer, laterId, earlierId, highestScore));

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, DEFAULT_FILTER);

        assertEquals(List.of("highest", "earlier-id", "later-id", "longer"), taskIds(suggestions));
    }

    @Test
    public void suggest_scoreExceedsIntRange_capsTotalAtMaximum() {
        TaskDefinition task = task("task").impactWeight(Integer.MAX_VALUE).build();
        RouteDefinition route = route("route", task.getId());
        SuggestionEngine engine = engine(List.of(task), route);
        SuggestionFilter filter = SuggestionFilter.builder().activeRouteId(route.getId()).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(Integer.MAX_VALUE, suggestions.get(0).getTotalScore());
    }

    @Test
    public void suggest_limitBelowEligibleCount_returnsHighestRankedTasks() {
        TaskDefinition lower = task("lower").impactWeight(1).build();
        TaskDefinition higher = task("higher").impactWeight(2).build();
        SuggestionEngine engine = engine(List.of(lower, higher));
        SuggestionFilter filter = SuggestionFilter.builder().maxResults(1).build();

        List<ScoredSuggestion> suggestions = engine.suggest(EMPTY_STATE, filter);

        assertEquals(List.of("higher"), taskIds(suggestions));
    }

    @Test(expected = IllegalArgumentException.class)
    public void maxResults_zeroValue_rejectsLimit() {
        SuggestionFilter.Builder builder = SuggestionFilter.builder();

        builder.maxResults(0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void maxEstimatedMinutes_negativeValue_rejectsLimit() {
        SuggestionFilter.Builder builder = SuggestionFilter.builder();

        builder.maxEstimatedMinutes(-1);
    }

    private static SuggestionEngine engine(List<TaskDefinition> tasks, RouteDefinition... routes) {
        GuideRepository repository = GuideRepository.of(tasks, List.of(routes));
        return new SuggestionEngine(repository, new RequirementEvaluator(repository));
    }

    private static List<String> taskIds(List<ScoredSuggestion> suggestions) {
        return suggestions.stream().map(suggestion -> suggestion.getTask().getId()).collect(Collectors.toList());
    }
}
