package com.ironmanautopilot.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import java.net.URI;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

final class Chapter2EnrichmentTest {
    private static final String ROUTE_ID = "bruhsailer";
    private static final Set<String> CHAPTER_TWO = Set.of("ch2-1", "ch2-2", "ch2-3");
    private static final GuideCatalog CATALOG = GuideRepository.loadFromClasspath(new Gson());

    @ParameterizedTest(name = "{0}")
    @MethodSource("chapterTasks")
    void getTask_chapterTwo_hasReferenceMetadata(String taskId) {
        TaskDefinition task = CATALOG.getTask(taskId);

        assertFalse(task.getSummary().orElseThrow().isBlank());
        URI wikiUrl = URI.create(task.getWikiUrl().orElseThrow());
        assertEquals("https", wikiUrl.getScheme());
        assertEquals("oldschool.runescape.wiki", wikiUrl.getAuthority());
        assertTrue(wikiUrl.getPath().startsWith("/w/"));
        assertTrue(wikiUrl.getPath().length() > "/w/".length());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("chapterSteps")
    void getStep_chapterTwo_hasLocationAndTips(String stepName, StepDefinition step) {
        assertFalse(step.getLocationHint().orElseThrow().isBlank(), stepName);
        assertTrue(step.getTips().size() >= 1 && step.getTips().size() <= 2, stepName);
        assertTrue(step.getTips().stream().noneMatch(String::isBlank), stepName);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("questSteps")
    void getStep_chapterTwoQuest_hasStartTarget(String stepName, StepDefinition step) {
        assertTrue(step.getWorldPoint().isPresent(), stepName);
        assertTrue(!step.getNpcIds().isEmpty() || !step.getObjectIds().isEmpty(), stepName);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("representativeQuests")
    void evaluate_questNotStarted_hasNavigationTarget(String taskId, Quest quest) {
        AutopilotSnapshot snapshot = evaluateQuest(taskId, quest, QuestState.NOT_STARTED);

        assertTrue(snapshot.getNavigationTarget().isPresent());
        assertFalse(snapshot.isGuidanceYieldedToQuestHelper());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("representativeQuests")
    void evaluate_questInProgress_yieldsToQuestHelper(String taskId, Quest quest) {
        AutopilotSnapshot snapshot = evaluateQuest(taskId, quest, QuestState.IN_PROGRESS);

        assertTrue(snapshot.isGuidanceYieldedToQuestHelper());
        assertTrue(snapshot.getNavigationTarget().isEmpty());
    }

    private static AutopilotSnapshot evaluateQuest(String taskId, Quest quest, QuestState questState) {
        TaskDefinition task = CATALOG.getTask(taskId);
        int questStepIndex = IntStream.range(0, task.getSteps().size())
            .filter(index -> task.getSteps().get(index).getQuest().filter(quest::equals).isPresent())
            .findFirst()
            .orElseThrow();
        AccountState account = AccountState.builder().questStates(Map.of(quest, questState)).build();
        AutopilotEngine engine = new AutopilotEngine(CATALOG, new RequirementEvaluator(CATALOG));

        AutopilotSnapshot snapshot = engine.evaluate(AutopilotRequest.builder(ROUTE_ID, account)
            .focusedTaskId(taskId)
            .stepCursor(Optional.of(new TaskStepCursor(taskId, questStepIndex)))
            .build());

        assertEquals(taskId, snapshot.getActiveTask().orElseThrow().getId());
        assertEquals(Optional.of(quest), snapshot.getActiveStep().orElseThrow().getQuest());
        return snapshot;
    }

    private static Stream<String> chapterTasks() {
        return CATALOG.findRoute(ROUTE_ID).orElseThrow().getChapters().stream()
            .filter(chapter -> CHAPTER_TWO.contains(chapter.getId()))
            .flatMap(chapter -> chapter.getTaskIds().stream());
    }

    private static Stream<Arguments> chapterSteps() {
        return stepsOfType(Optional.empty());
    }

    private static Stream<Arguments> questSteps() {
        return stepsOfType(Optional.of(StepType.DO_QUEST));
    }

    private static Stream<Arguments> stepsOfType(Optional<StepType> type) {
        return chapterTasks().map(CATALOG::getTask).flatMap(task -> IntStream.range(0, task.getSteps().size())
            .filter(index -> type.map(expected -> task.getSteps().get(index).getType() == expected).orElse(true))
            .mapToObj(index -> Arguments.of(task.getId() + " step " + (index + 1), task.getSteps().get(index))));
    }

    private static Stream<Arguments> representativeQuests() {
        return Stream.of(
            Arguments.of("quest_recipe_for_disaster", Quest.RECIPE_FOR_DISASTER__CULINAROMANCER),
            Arguments.of("quest_song_of_the_elves", Quest.SONG_OF_THE_ELVES));
    }
}
