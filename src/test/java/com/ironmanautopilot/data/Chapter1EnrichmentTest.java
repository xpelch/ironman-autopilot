package com.ironmanautopilot.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

final class Chapter1EnrichmentTest {
    private static final String ROUTE_ID = "bruhsailer";
    private static final Set<String> CHAPTER_ONE = Set.of("ch1-1", "ch1-2", "ch1-3", "ch1-4");
    private static final String WIKI_URL_PREFIX = "https://oldschool.runescape.wiki/w/";
    private static final GuideCatalog CATALOG = GuideRepository.loadFromClasspath(new Gson());

    @ParameterizedTest(name = "{0}")
    @MethodSource("chapterTasks")
    void getTask_chapterOne_hasReferenceMetadata(String taskId) {
        TaskDefinition task = CATALOG.getTask(taskId);

        assertFalse(task.getSummary().orElseThrow().isBlank());
        String wikiUrl = task.getWikiUrl().orElseThrow();
        assertTrue(wikiUrl.startsWith(WIKI_URL_PREFIX));
        assertTrue(wikiUrl.length() > WIKI_URL_PREFIX.length());
        assertTrue(wikiUrl.codePoints().noneMatch(character ->
            Character.isWhitespace(character) || Character.isSpaceChar(character)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("chapterSteps")
    void getStep_chapterOne_hasLocationAndTips(String stepName, StepDefinition step) {
        assertFalse(step.getLocationHint().orElseThrow().isBlank(), stepName);
        assertTrue(step.getTips().size() >= 1 && step.getTips().size() <= 2, stepName);
        assertTrue(step.getTips().stream().noneMatch(String::isBlank), stepName);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("questSteps")
    void getStep_notStartedQuest_hasStartTarget(String stepName, StepDefinition step) {
        assertTrue(step.getWorldPoint().isPresent(), stepName);
        assertTrue(!step.getNpcIds().isEmpty() || !step.getObjectIds().isEmpty(), stepName);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("questGuidanceStates")
    void evaluate_cooksAssistant_guidesOnlyBeforeQuestStarts(QuestState questState, boolean expectedGuidance) {
        AutopilotEngine engine = new AutopilotEngine(CATALOG, new RequirementEvaluator(CATALOG));
        AccountState account = AccountState.builder()
            .questStates(Map.of(Quest.COOKS_ASSISTANT, questState))
            .build();

        AutopilotSnapshot snapshot = engine.evaluate(AutopilotRequest.builder(ROUTE_ID, account).build());

        assertEquals("quest_cooks_assistant", snapshot.getActiveTask().orElseThrow().getId());
        assertEquals(Quest.COOKS_ASSISTANT, snapshot.getActiveStep().orElseThrow().getQuest().orElseThrow());
        assertEquals(expectedGuidance, snapshot.getNavigationTarget().isPresent());
        assertEquals(expectedGuidance, !snapshot.getHighlightNpcIds().isEmpty());
        assertEquals(!expectedGuidance, snapshot.isGuidanceYieldedToQuestHelper());
    }

    private static Stream<String> chapterTasks() {
        return CATALOG.findRoute(ROUTE_ID).orElseThrow().getChapters().stream()
            .filter(chapter -> CHAPTER_ONE.contains(chapter.getId()))
            .flatMap(chapter -> chapter.getTaskIds().stream());
    }

    private static Stream<Arguments> chapterSteps() {
        return chapterTaskDefinitions().flatMap(task -> IntStream.range(0, task.getSteps().size())
            .mapToObj(index -> Arguments.of(stepName(task, index), task.getSteps().get(index))));
    }

    private static Stream<Arguments> questSteps() {
        return chapterTaskDefinitions().flatMap(task -> IntStream.range(0, task.getSteps().size())
            .filter(index -> task.getSteps().get(index).getType() == StepType.DO_QUEST)
            .mapToObj(index -> Arguments.of(stepName(task, index), task.getSteps().get(index))));
    }

    private static Stream<TaskDefinition> chapterTaskDefinitions() {
        return chapterTasks().map(CATALOG::getTask);
    }

    private static String stepName(TaskDefinition task, int index) {
        return task.getId() + " step " + (index + 1);
    }

    private static Stream<Arguments> questGuidanceStates() {
        return Stream.of(
            Arguments.of(QuestState.NOT_STARTED, true),
            Arguments.of(QuestState.IN_PROGRESS, false));
    }
}
