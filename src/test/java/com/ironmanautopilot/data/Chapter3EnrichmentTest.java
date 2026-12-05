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
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public final class Chapter3EnrichmentTest {
    private static final String ROUTE_ID = "bruhsailer";
    private static final Set<String> CHAPTER_IDS = Set.of("ch3-1", "ch3-2");
    private static final GuideCatalog CATALOG = GuideRepository.loadFromClasspath(new Gson());

    @ParameterizedTest(name = "{0}")
    @MethodSource("chapterTasks")
    void chapterTask_enriched_hasSummaryAndWikiUrl(String taskId) {
        TaskDefinition task = CATALOG.getTask(taskId);

        assertTrue(task.getSummary().filter(summary -> !summary.isBlank()).isPresent());
        assertTrue(task.getWikiUrl().filter(url -> url.matches("https://oldschool\\.runescape\\.wiki/w/\\S+")).isPresent());
    }

    @ParameterizedTest(name = "{0}: step {index}")
    @MethodSource("chapterSteps")
    void chapterStep_enriched_hasLocationHintAndTips(String taskId, StepDefinition step) {
        assertTrue(step.getLocationHint().filter(hint -> !hint.isBlank()).isPresent(), taskId);
        assertTrue(step.getTips().size() >= 1 && step.getTips().size() <= 2, taskId);
        assertTrue(step.getTips().stream().noneMatch(String::isBlank), taskId);
    }

    @ParameterizedTest(name = "{0}: quest step {index}")
    @MethodSource("chapterQuestSteps")
    void chapterStep_quest_hasStartPointAndHighlight(String taskId, StepDefinition step) {
        assertTrue(step.getWorldPoint().isPresent(), taskId);
        assertTrue(!step.getNpcIds().isEmpty() || !step.getObjectIds().isEmpty(), taskId);
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("representativeQuests")
    void evaluate_questNotStarted_guidesToQuestStart(String taskId, Quest quest) {
        StepDefinition step = questStep(taskId, quest);

        AutopilotSnapshot snapshot = evaluateQuest(taskId, quest, QuestState.NOT_STARTED);

        assertEquals(Optional.of(step), snapshot.getActiveStep());
        assertFalse(snapshot.isGuidanceYieldedToQuestHelper());
        assertEquals(step.getWorldPoint(), snapshot.getNavigationTarget());
        assertEquals(step.getNpcIds(), snapshot.getHighlightNpcIds());
        assertEquals(step.getObjectIds(), snapshot.getHighlightObjectIds());
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("representativeQuests")
    void evaluate_questInProgress_yieldsToQuestHelper(String taskId, Quest quest) {
        StepDefinition step = questStep(taskId, quest);

        AutopilotSnapshot snapshot = evaluateQuest(taskId, quest, QuestState.IN_PROGRESS);

        assertEquals(Optional.of(step), snapshot.getActiveStep());
        assertTrue(snapshot.isGuidanceYieldedToQuestHelper());
        assertTrue(snapshot.getNavigationTarget().isEmpty());
        assertTrue(snapshot.getHighlightNpcIds().isEmpty());
        assertTrue(snapshot.getHighlightObjectIds().isEmpty());
    }

    private static Stream<String> chapterTasks() {
        return CATALOG.findRoute(ROUTE_ID).orElseThrow().getChapters().stream()
            .filter(chapter -> CHAPTER_IDS.contains(chapter.getId()))
            .flatMap(chapter -> chapter.getTaskIds().stream());
    }

    private static Stream<Arguments> chapterSteps() {
        return chapterTasks().flatMap(taskId -> CATALOG.getTask(taskId).getSteps().stream()
            .map(step -> Arguments.of(taskId, step)));
    }

    private static Stream<Arguments> chapterQuestSteps() {
        return chapterTasks().flatMap(taskId -> CATALOG.getTask(taskId).getSteps().stream()
            .filter(step -> step.getType() == StepType.DO_QUEST)
            .map(step -> Arguments.of(taskId, step)));
    }

    private static Stream<Arguments> representativeQuests() {
        return Stream.of(
            Arguments.of("quest_dragon_slayer_ii", Quest.DRAGON_SLAYER_II),
            Arguments.of("quest_desert_treasure_ii", Quest.DESERT_TREASURE_II__THE_FALLEN_EMPIRE));
    }

    private static StepDefinition questStep(String taskId, Quest quest) {
        return CATALOG.getTask(taskId).getSteps().stream()
            .filter(step -> step.getQuest().filter(quest::equals).isPresent())
            .findFirst().orElseThrow();
    }

    private static AutopilotSnapshot evaluateQuest(String taskId, Quest quest, QuestState questState) {
        TaskDefinition task = CATALOG.getTask(taskId);
        int stepIndex = task.getSteps().indexOf(questStep(taskId, quest));
        AccountState state = AccountState.builder().questStates(Map.of(quest, questState)).build();
        AutopilotEngine engine = new AutopilotEngine(CATALOG, new RequirementEvaluator(CATALOG));
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, state)
            .focusedTaskId(taskId)
            .stepCursor(Optional.of(new TaskStepCursor(taskId, stepIndex)))
            .build();

        return engine.evaluate(request);
    }
}
