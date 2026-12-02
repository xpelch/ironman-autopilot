package com.ironmanautopilot.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.model.WorldLocation;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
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
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public final class GuideRepositoryTest {
    private static final String MANIFEST_PATH = "data/manifest.json";
    private static final String TASK_FILE = "tasks/test.json";
    private static final String MINIMAL_TASK = "{\"id\":\"test\",\"title\":\"Test\",\"category\":\"QUEST\",";

    @Test
    public void loadFromClasspath_bundledManifest_loadsOrderedSeedRoute() {
        Gson baseGson = new GsonBuilder().create();

        GuideRepository repository = GuideRepository.loadFromClasspath(baseGson);

        List<String> expectedTaskIds = List.of("quest_waterfall", "unlock_ardougne_cloak_1", "unlock_fairy_rings");
        RouteDefinition route = repository.findRoute("bruhsailer-ch1").orElseThrow();
        QuestRequirement waterfall = (QuestRequirement) repository.getTask("quest_waterfall").getCompletion();
        StepDefinition claimCloak = repository.getTask("unlock_ardougne_cloak_1").getSteps().get(2);
        assertEquals(List.of(route), repository.getAllRoutes());
        assertEquals(expectedTaskIds, route.getOrderedTaskIds());
        assertEquals(expectedTaskIds, repository.getAllTasks().stream().map(TaskDefinition::getId).collect(Collectors.toList()));
        assertEquals(Quest.WATERFALL_QUEST, waterfall.getQuest());
        assertEquals(QuestState.FINISHED, waterfall.getState());
        assertEquals(List.of(NpcID.ARDY_TWOPINTS_DIARY), claimCloak.getNpcIds());
        assertEquals(Optional.of(new WorldLocation(2574, 3323, 0)), claimCloak.getWorldPoint());
        assertEquals(Set.of(VarbitID.ARDOUGNE_DIARY_EASY_COMPLETE, VarbitID.FAIRY2_QUEENCURE_QUEST),
            repository.getReferencedVarbitIds());
    }

    @Test
    public void loadFromClasspath_missingManifest_reportsResourcePath() {
        ClassLoader resources = resources(Map.of());

        GuideDataException exception = expectGuideDataException(
            () -> GuideRepository.loadFromClasspath(new GsonBuilder().create(), resources));

        assertTrue(exception.getMessage(), exception.getMessage().contains(MANIFEST_PATH));
    }

    @Test
    public void loadFromClasspath_missingTaskFile_reportsResourcePath() {
        ClassLoader resources = resources(Map.of(MANIFEST_PATH, manifest()));

        GuideDataException exception = expectGuideDataException(
            () -> GuideRepository.loadFromClasspath(new GsonBuilder().create(), resources));

        assertTrue(exception.getMessage(), exception.getMessage().contains("data/" + TASK_FILE));
    }

    @Test
    public void loadFromClasspath_malformedTaskFile_reportsFieldAndResourcePath() {
        String tasks = "[" + MINIMAL_TASK + "\"completion\":{\"type\":\"QUEST\",\"quest\":\"FAKE_QUEST\",\"state\":\"FINISHED\"}}]";
        ClassLoader resources = resources(Map.of(MANIFEST_PATH, manifest(), "data/" + TASK_FILE, tasks));

        GuideDataException exception = expectGuideDataException(
            () -> GuideRepository.loadFromClasspath(new GsonBuilder().create(), resources));

        assertTrue(exception.getMessage(), exception.getMessage().contains("data/" + TASK_FILE));
        assertTrue(exception.getMessage(), exception.getMessage().contains("Field 'quest'"));
        assertTrue(exception.getMessage(), exception.getMessage().contains("FAKE_QUEST"));
    }

    @Test
    public void readTasks_nestedRequirements_decodesEveryRequirementType() {
        GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());
        String requirements = String.join(",",
            "{\"type\":\"SKILL\",\"skill\":\"MINING\",\"level\":10}",
            "{\"type\":\"QUEST\",\"quest\":\"WATERFALL_QUEST\",\"state\":\"FINISHED\"}",
            "{\"type\":\"VARBIT\",\"varbitId\":1,\"minValue\":5}",
            "{\"type\":\"VARP\",\"varpId\":2,\"minValue\":0}",
            "{\"type\":\"ITEM_INVENTORY\",\"itemId\":995,\"quantity\":1}",
            "{\"type\":\"ITEM_BANK\",\"itemId\":995,\"quantity\":2}",
            "{\"type\":\"ITEM_OWNED\",\"itemId\":995,\"quantity\":3}",
            "{\"type\":\"TASK_COMPLETED\",\"taskId\":\"first\"}",
            "{\"type\":\"ANY_OF\",\"conditions\":[{\"type\":\"MANUAL\"}]}");
        StringReader input = new StringReader("[" + MINIMAL_TASK
            + "\"completion\":{\"type\":\"ALL_OF\",\"conditions\":[" + requirements + "]}}]");

        Requirement completion = codec.readTasks(input).get(0).getCompletion();

        Set<RequirementType> types = GuideRequirements.flatten(completion).stream()
            .map(Requirement::getType)
            .collect(Collectors.toSet());
        assertEquals(EnumSet.allOf(RequirementType.class), types);
    }

    @Test
    public void readTasks_missingCompletion_reportsRequiredField() {
        GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());
        StringReader input = new StringReader("[" + MINIMAL_TASK + "\"steps\":[]}]");

        GuideDataException exception = expectGuideDataException(() -> codec.readTasks(input));

        assertTrue(exception.getMessage(), exception.getMessage().contains("Missing field 'completion'"));
    }

    @Test
    public void readTasks_fractionalQuantity_rejectsValue() {
        GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());
        StringReader input = new StringReader("[" + MINIMAL_TASK
            + "\"completion\":{\"type\":\"ITEM_BANK\",\"itemId\":995,\"quantity\":1.5}}]");

        GuideDataException exception = expectGuideDataException(() -> codec.readTasks(input));

        assertTrue(exception.getMessage(), exception.getMessage().contains("Field 'quantity': Expected a 32-bit integer"));
    }

    @Test
    public void readTasks_invalidItemQuantity_reportsRecommendedItem() {
        GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());
        StringReader input = new StringReader("[" + MINIMAL_TASK + "\"completion\":{\"type\":\"MANUAL\"},"
            + "\"recommendedItems\":[{\"itemId\":995,\"quantity\":0}]}]");

        GuideDataException exception = expectGuideDataException(() -> codec.readTasks(input));

        assertTrue(exception.getMessage(), exception.getMessage().contains("Field 'recommendedItems'"));
        assertTrue(exception.getMessage(), exception.getMessage().contains("Item ID and quantity must be positive"));
    }

    @Test
    public void readTasks_outOfRangePlane_reportsWorldPoint() {
        GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());
        StringReader input = new StringReader("[" + MINIMAL_TASK + "\"completion\":{\"type\":\"MANUAL\"},"
            + "\"steps\":[{\"type\":\"GO_TO\",\"description\":\"Walk\",\"worldPoint\":{\"x\":0,\"y\":0,\"plane\":4}}]}]");

        GuideDataException exception = expectGuideDataException(() -> codec.readTasks(input));

        assertTrue(exception.getMessage(), exception.getMessage().contains("Field 'worldPoint'"));
        assertTrue(exception.getMessage(), exception.getMessage().contains("Plane must be between 0 and 3"));
    }

    @Test
    public void readRoute_unterminatedJson_rejectsMalformedDocument() {
        GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());
        StringReader input = new StringReader("{\"id\":");

        GuideDataException exception = expectGuideDataException(() -> codec.readRoute(input));

        assertTrue(exception.getMessage(), exception.getMessage().contains("Invalid guide JSON"));
    }

    @Test
    public void of_nestedVarRequirements_indexesBothRequirementTrees() {
        TaskDefinition task = task("first")
            .prerequisites(new AllOfRequirement(List.of(new VarbitRequirement(10, 1), new VarpRequirement(20, 2))))
            .completion(new AnyOfRequirement(List.of(new VarbitRequirement(11, 1), new VarpRequirement(21, 2))))
            .build();

        GuideRepository repository = GuideRepository.of(List.of(task), List.of());

        assertEquals(Set.of(10, 11), repository.getReferencedVarbitIds());
        assertEquals(Set.of(20, 21), repository.getReferencedVarpIds());
    }

    @Test
    public void getDownstreamUnlockCounts_diamondDependencies_countsDistinctPrerequisiteDependents() {
        TaskDefinition first = task("first").build();
        TaskDefinition left = task("left").prerequisites(new TaskCompletedRequirement("first")).build();
        TaskDefinition right = task("right").prerequisites(new TaskCompletedRequirement("first")).build();
        TaskDefinition last = task("last").prerequisites(new AllOfRequirement(List.of(
            new TaskCompletedRequirement("left"), new TaskCompletedRequirement("right")))).build();
        TaskDefinition completionOnly = task("completion-only").completion(new TaskCompletedRequirement("first")).build();
        GuideRepository repository = GuideRepository.of(List.of(first, left, right, last, completionOnly), List.of());

        Map<String, Integer> counts = repository.getDownstreamUnlockCounts();

        assertEquals(Map.of("first", 3, "left", 1, "right", 1, "last", 0, "completion-only", 0), counts);
    }

    @Test
    public void of_mutableInputs_preservesTaskAndRouteSnapshots() {
        Set<TaskTag> tags = new HashSet<>(Set.of(TaskTag.ACTIVE));
        List<StepDefinition> steps = new ArrayList<>(List.of(StepDefinition.builder(StepType.NOTE, "Continue").build()));
        List<Requirement> conditions = new ArrayList<>(List.of(new VarbitRequirement(10, 1)));
        TaskDefinition task = task("first").tags(tags).steps(steps).prerequisites(new AllOfRequirement(conditions)).build();
        List<TaskDefinition> tasks = new ArrayList<>(List.of(task));
        List<String> chapterTaskIds = new ArrayList<>(List.of("first"));
        List<ChapterDefinition> chapters = new ArrayList<>(List.of(new ChapterDefinition("start", "Start", chapterTaskIds)));
        RouteDefinition route = RouteDefinition.builder("route", "Test route", "Test data").chapters(chapters).build();
        List<RouteDefinition> routes = new ArrayList<>(List.of(route));
        GuideRepository repository = GuideRepository.of(tasks, routes);

        List.of(tags, steps, conditions, tasks, chapterTaskIds, chapters, routes).forEach(collection -> collection.clear());

        assertEquals(List.of(task), repository.getAllTasks());
        assertEquals(List.of(route), repository.getAllRoutes());
        assertEquals(List.of("first"), route.getOrderedTaskIds());
        assertEquals(Set.of(TaskTag.ACTIVE), task.getTags());
        assertEquals(1, task.getSteps().size());
        assertEquals(1, task.getPrerequisites().getConditions().size());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void getAllTasks_attemptToMutateList_rejectsChange() {
        TaskDefinition task = task("first").build();
        GuideRepository repository = GuideRepository.of(List.of(task), List.of());

        repository.getAllTasks().clear();
    }

    @Test
    public void of_unknownChapterTask_rejectsGuide() {
        RouteDefinition route = RouteDefinition.builder("route", "Test route", "Test data")
            .chapters(List.of(new ChapterDefinition("chapter", "Chapter", List.of("missing"))))
            .build();

        GuideDataException exception = expectGuideDataException(() -> GuideRepository.of(List.of(), List.of(route)));

        assertTrue(exception.getMessage(), exception.getMessage().contains("unknown task ID 'missing'"));
    }

    @Test
    public void findTask_unknownTask_returnsEmpty() {
        GuideRepository repository = GuideRepository.of(List.of(task("first").build()), List.of());

        Optional<TaskDefinition> result = repository.findTask("missing");

        assertFalse(result.isPresent());
    }

    @Test(expected = NoSuchElementException.class)
    public void getTask_unknownTask_throws() {
        GuideRepository repository = GuideRepository.of(List.of(task("first").build()), List.of());

        repository.getTask("missing");
    }

    private static TaskDefinition.Builder task(String taskId) {
        return TaskDefinition.builder(taskId, "Task " + taskId, TaskCategory.UNLOCK)
            .completion(new ManualRequirement());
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

    private static GuideDataException expectGuideDataException(Runnable operation) {
        try {
            operation.run();
        } catch (GuideDataException exception) {
            return exception;
        }

        throw new AssertionError("Expected a GuideDataException");
    }
}
