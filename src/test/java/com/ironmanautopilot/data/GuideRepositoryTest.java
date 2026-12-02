package com.ironmanautopilot.data;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.model.WorldLocation;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.api.Test;

public final class GuideRepositoryTest {
    private static final String MANIFEST_PATH = "data/manifest.json";
    private static final String TASK_FILE = "tasks/test.json";
    private static final String MINIMAL_TASK = "{\"id\":\"test\",\"title\":\"Test\",\"category\":\"QUEST\",";

    @Test
    void loadFromClasspath_bundledManifest_loadsOrderedSeedRoute() {
        Gson baseGson = new GsonBuilder().create();

        GuideCatalog catalog = GuideRepository.loadFromClasspath(baseGson);

        List<String> expectedTaskIds = List.of("quest_waterfall", "unlock_ardougne_cloak_1", "unlock_fairy_rings");
        RouteDefinition route = catalog.findRoute("bruhsailer-ch1").orElseThrow();
        QuestRequirement waterfall = (QuestRequirement) catalog.getTask("quest_waterfall").getCompletion();
        StepDefinition claimCloak = catalog.getTask("unlock_ardougne_cloak_1").getSteps().get(2);

        assertEquals(List.of(route), catalog.getAllRoutes());
        assertEquals(expectedTaskIds, route.getOrderedTaskIds());
        assertEquals(
            expectedTaskIds,
            catalog.getAllTasks().stream().map(TaskDefinition::getId).collect(Collectors.toList()));
        assertEquals(Quest.WATERFALL_QUEST, waterfall.getQuest());
        assertEquals(QuestState.FINISHED, waterfall.getState());
        assertEquals(List.of(NpcID.ARDY_TWOPINTS_DIARY), claimCloak.getNpcIds());
        assertEquals(Optional.of(new WorldLocation(2574, 3323, 0)), claimCloak.getWorldPoint());
        assertEquals(
            Set.of(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, VarbitID.ARDOUGNE_EASY_REWARD, VarbitID.FAIRY2_QUEENCURE_QUEST),
            catalog.getReferencedVarbitIds());
    }

    @Test
    void loadFromClasspath_missingManifest_reportsResourcePath() {
        ClassLoader resources = resources(Map.of());

        GuideDataException exception = assertThrows(GuideDataException.class,
            () -> GuideRepository.loadFromClasspath(new GsonBuilder().create(), resources));

        assertTrue(exception.getMessage().contains(MANIFEST_PATH), exception::getMessage);
    }

    @Test
    void loadFromClasspath_missingTaskFile_reportsResourcePath() {
        ClassLoader resources = resources(Map.of(MANIFEST_PATH, manifest()));

        GuideDataException exception = assertThrows(GuideDataException.class,
            () -> GuideRepository.loadFromClasspath(new GsonBuilder().create(), resources));

        assertTrue(exception.getMessage().contains("data/" + TASK_FILE), exception::getMessage);
    }

    @Test
    void loadFromClasspath_malformedTaskFile_reportsFieldAndResourcePath() {
        String tasks = "[" + MINIMAL_TASK
            + "\"completion\":{\"type\":\"QUEST\",\"quest\":\"FAKE_QUEST\",\"state\":\"FINISHED\"}}]";
        ClassLoader resources = resources(Map.of(MANIFEST_PATH, manifest(), "data/" + TASK_FILE, tasks));

        GuideDataException exception = assertThrows(GuideDataException.class,
            () -> GuideRepository.loadFromClasspath(new GsonBuilder().create(), resources));

        assertTrue(exception.getMessage().contains("data/" + TASK_FILE), exception::getMessage);
        assertTrue(exception.getMessage().contains("Field 'quest'"), exception::getMessage);
        assertTrue(exception.getMessage().contains("FAKE_QUEST"), exception::getMessage);
    }

    @Test
    void of_nestedVarRequirements_indexesTaskAndStepRequirements() {
        TaskDefinition task = task("first")
            .prerequisites(new AllOfRequirement(List.of(new VarbitRequirement(10, 1), new VarpRequirement(20, 2))))
            .completion(new AnyOfRequirement(List.of(new VarbitRequirement(11, 1), new VarpRequirement(21, 2))))
            .steps(List.of(StepDefinition.builder(StepType.NOTE, "Complete the step")
                .completion(new AllOfRequirement(List.of(new VarbitRequirement(12, 1), new VarpRequirement(22, 2))))
                .build()))
            .build();

        GuideCatalog catalog = GuideRepository.of(List.of(task), List.of());

        assertEquals(Set.of(10, 11, 12), catalog.getReferencedVarbitIds());
        assertEquals(Set.of(20, 21, 22), catalog.getReferencedVarpIds());
    }

    @Test
    void getReferencedQuests_requirementsAndQuestSteps_indexesDistinctQuests() {
        Quest prerequisiteQuest = Quest.COOKS_ASSISTANT;
        Quest completionQuest = Quest.DORICS_QUEST;
        Quest stepQuest = Quest.WATERFALL_QUEST;
        Quest stepCompletionQuest = Quest.RUNE_MYSTERIES;
        TaskDefinition task = task("quest-index")
            .prerequisites(new AllOfRequirement(List.of(new QuestRequirement(prerequisiteQuest, QuestState.FINISHED))))
            .completion(new AnyOfRequirement(List.of(new QuestRequirement(completionQuest, QuestState.FINISHED))))
            .steps(List.of(
                StepDefinition.builder(StepType.DO_QUEST, "Do the quest").quest(stepQuest).build(),
                StepDefinition.builder(StepType.DO_QUEST, "Finish the quest").quest(completionQuest).build(),
                StepDefinition.builder(StepType.NOTE, "Check the quest")
                    .completion(new QuestRequirement(stepCompletionQuest, QuestState.FINISHED)).build()))
            .build();

        GuideCatalog catalog = GuideRepository.of(List.of(task), List.of());

        assertEquals(Set.of(prerequisiteQuest, completionQuest, stepQuest, stepCompletionQuest), catalog.getReferencedQuests());
        assertThrows(UnsupportedOperationException.class, () -> catalog.getReferencedQuests().clear());
    }

    @Test
    void getReferencedNpcIds_multipleTasks_indexesDistinctStepNpcIds() {
        TaskDefinition first = task("first").steps(List.of(
            StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to Hans")
                .npcIds(List.of(NpcID.HANS))
                .build())).build();
        TaskDefinition next = task("next").steps(List.of(
            StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to a guide")
                .npcIds(List.of(NpcID.HANS, NpcID.ARDY_TWOPINTS_DIARY))
                .build())).build();

        GuideCatalog catalog = GuideRepository.of(List.of(first, next), List.of());

        assertEquals(Set.of(NpcID.HANS, NpcID.ARDY_TWOPINTS_DIARY), catalog.getReferencedNpcIds());
        assertThrows(UnsupportedOperationException.class, () -> catalog.getReferencedNpcIds().clear());
    }

    @Test
    void getReferencedObjectIds_multipleSteps_indexesDistinctStepObjectIds() {
        TaskDefinition task = task("object-index").steps(List.of(
            StepDefinition.builder(StepType.INTERACT_OBJECT, "Open the bank")
                .objectIds(List.of(ObjectID.BANKBOOTH))
                .build(),
            StepDefinition.builder(StepType.INTERACT_OBJECT, "Deposit an item")
                .objectIds(List.of(ObjectID.BANKBOOTH, ObjectID.BANK_DEPOSIT_BOX))
                .build())).build();

        GuideCatalog catalog = GuideRepository.of(List.of(task), List.of());

        assertEquals(Set.of(ObjectID.BANKBOOTH, ObjectID.BANK_DEPOSIT_BOX), catalog.getReferencedObjectIds());
        assertThrows(UnsupportedOperationException.class, () -> catalog.getReferencedObjectIds().clear());
    }

    @Test
    void getDownstreamUnlockCounts_diamondDependencies_countsDistinctPrerequisiteDependents() {
        TaskDefinition first = task("first").build();
        TaskDefinition left = task("left").prerequisites(new TaskCompletedRequirement("first")).build();
        TaskDefinition right = task("right").prerequisites(new TaskCompletedRequirement("first")).build();
        TaskDefinition last = task("last").prerequisites(new AllOfRequirement(List.of(
            new TaskCompletedRequirement("left"),
            new TaskCompletedRequirement("right")))).build();
        TaskDefinition completionOnly = task("completion-only")
            .completion(new TaskCompletedRequirement("first"))
            .build();
        GuideCatalog catalog = GuideRepository.of(List.of(first, left, right, last, completionOnly), List.of());

        Map<String, Integer> counts = catalog.getDownstreamUnlockCounts();

        assertEquals(Map.of("first", 3, "left", 1, "right", 1, "last", 0, "completion-only", 0), counts);
    }

    @Test
    void of_mutableInputs_preservesTaskAndRouteSnapshots() {
        Set<TaskTag> tags = new HashSet<>(Set.of(TaskTag.ACTIVE));
        List<StepDefinition> steps = new ArrayList<>(List.of(StepDefinition.builder(StepType.NOTE, "Continue").build()));
        List<Requirement> conditions = new ArrayList<>(List.of(new VarbitRequirement(10, 1)));
        TaskDefinition task = task("first").tags(tags).steps(steps).prerequisites(new AllOfRequirement(conditions)).build();
        List<TaskDefinition> tasks = new ArrayList<>(List.of(task));
        List<String> chapterTaskIds = new ArrayList<>(List.of("first"));
        List<ChapterDefinition> chapters = new ArrayList<>(List.of(new ChapterDefinition("start", "Start", chapterTaskIds)));
        RouteDefinition route = RouteDefinition.builder("route", "Test route", "Test data").chapters(chapters).build();
        List<RouteDefinition> routes = new ArrayList<>(List.of(route));
        GuideCatalog catalog = GuideRepository.of(tasks, routes);

        List.of(tags, steps, conditions, tasks, chapterTaskIds, chapters, routes).forEach(collection -> collection.clear());

        assertEquals(List.of(task), catalog.getAllTasks());
        assertEquals(List.of(route), catalog.getAllRoutes());
        assertEquals(List.of("first"), route.getOrderedTaskIds());
        assertEquals(Set.of(TaskTag.ACTIVE), task.getTags());
        assertEquals(1, task.getSteps().size());
        assertEquals(1, task.getPrerequisites().getConditions().size());
    }

    @Test
    void getAllTasks_attemptToMutateList_rejectsChange() {
        TaskDefinition task = task("first").build();
        GuideCatalog catalog = GuideRepository.of(List.of(task), List.of());

        assertThrows(UnsupportedOperationException.class, () -> catalog.getAllTasks().clear());
    }

    @Test
    void of_unknownChapterTask_rejectsGuide() {
        RouteDefinition route = RouteDefinition.builder("route", "Test route", "Test data")
            .chapters(List.of(new ChapterDefinition("chapter", "Chapter", List.of("missing"))))
            .build();

        GuideDataException exception = assertThrows(
            GuideDataException.class,
            () -> GuideRepository.of(List.of(), List.of(route)));

        assertTrue(exception.getMessage().contains("unknown task ID 'missing'"), exception::getMessage);
    }

    @Test
    void findTask_unknownTask_returnsEmpty() {
        GuideCatalog catalog = GuideRepository.of(List.of(task("first").build()), List.of());

        Optional<TaskDefinition> result = catalog.findTask("missing");

        assertFalse(result.isPresent());
    }

    @Test
    void getTask_unknownTask_throws() {
        GuideCatalog catalog = GuideRepository.of(List.of(task("first").build()), List.of());

        assertThrows(NoSuchElementException.class, () -> catalog.getTask("missing"));
    }

    private static String manifest() {
        return "{\"taskFiles\":[\"" + TASK_FILE + "\"],\"routeFiles\":[]}";
    }

    private static ClassLoader resources(Map<String, String> files) {
        return new ClassLoader(null) {
            @Override
            public InputStream getResourceAsStream(String name) {
                String content = files.get(name);
                return content == null ? null : new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
            }
        };
    }
}
