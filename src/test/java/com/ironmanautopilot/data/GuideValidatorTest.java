package com.ironmanautopilot.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.model.WorldLocation;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import org.junit.Test;

public final class GuideValidatorTest {
    @Test
    public void validate_validGuide_acceptsAllStepTypes() {
        WorldLocation location = new WorldLocation(3200, 3200, 0);
        ItemRequirement item = new ItemRequirement(995, 1);
        TaskDefinition firstTask = task("first").build();
        TaskDefinition secondTask = task("second")
            .prerequisites(new TaskCompletedRequirement("first"))
            .steps(List.of(
                step(StepType.GO_TO).worldPoint(location).radius(2).build(),
                step(StepType.TALK_TO_NPC).npcIds(List.of(1)).build(),
                step(StepType.INTERACT_OBJECT).objectIds(List.of(2)).build(),
                step(StepType.WITHDRAW_BANK).items(List.of(item)).build(),
                step(StepType.BUY_SHOP).npcIds(List.of(1)).items(List.of(item)).build(),
                step(StepType.DO_QUEST).quest(Quest.WATERFALL_QUEST).build(),
                step(StepType.SKILL_UNTIL).skill(Skill.THIEVING).targetLevel(99).build(),
                step(StepType.NOTE).build()))
            .build();
        RouteDefinition route = route("route", new ChapterDefinition("chapter", "Chapter", List.of("first", "second")));

        GuideValidationResult result = GuideValidator.validate(List.of(firstTask, secondTask), List.of(route));

        assertTrue(result.getErrors().toString(), result.isValid());
    }

    @Test
    public void validate_duplicateAndBlankTaskIds_reportsInvalidTasks() {
        TaskDefinition firstTask = task("first").build();
        TaskDefinition blankTask = TaskDefinition.builder(" ", " ", TaskCategory.UNLOCK)
            .completion(new ManualRequirement())
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(firstTask, firstTask, blankTask), List.of());

        assertErrorsContain(result, "Duplicate task ID: first", "Task ID must not be blank", "title must not be blank");
    }

    @Test
    public void validate_outOfRangeValues_reportsInvalidRequirementsAndSteps() {
        TaskDefinition task = task("first")
            .estimatedMinutes(-1)
            .impactWeight(-1)
            .prerequisites(new AllOfRequirement(List.of(
                new SkillRequirement(Skill.THIEVING, 100),
                new VarpRequirement(-1, 0),
                new VarbitRequirement(-1, 0))))
            .completion(new ItemQuantityRequirement(RequirementType.ITEM_OWNED, 0, 0))
            .steps(List.of(step(StepType.TALK_TO_NPC).npcIds(List.of(0)).radius(-1).build(),
                step(StepType.INTERACT_OBJECT).objectIds(List.of(-1)).build(),
                step(StepType.SKILL_UNTIL).skill(Skill.THIEVING).targetLevel(100).build()))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "estimatedMinutes must be non-negative", "impactWeight must be non-negative",
            "level must be between 1 and 99", "varpId must be non-negative", "varbitId must be non-negative",
            "itemId must be positive", "quantity must be positive", "npcIds must be positive",
            "radius must be non-negative", "objectIds must be positive", "targetLevel must be between 1 and 99");
    }

    @Test
    public void validate_stepsMissingRequiredFields_reportsEachMissingField() {
        TaskDefinition task = task("first").steps(List.of(
            step(StepType.GO_TO).build(),
            step(StepType.TALK_TO_NPC).build(),
            step(StepType.INTERACT_OBJECT).build(),
            step(StepType.WITHDRAW_BANK).build(),
            step(StepType.BUY_SHOP).build(),
            step(StepType.DO_QUEST).build(),
            step(StepType.SKILL_UNTIL).build(),
            StepDefinition.builder(StepType.NOTE, " ").build())).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "GO_TO requires worldPoint", "TALK_TO_NPC requires npcIds",
            "INTERACT_OBJECT requires objectIds", "WITHDRAW_BANK requires items", "BUY_SHOP requires npcIds",
            "BUY_SHOP requires items", "DO_QUEST requires quest", "SKILL_UNTIL requires skill",
            "targetLevel must be between 1 and 99", "description must not be blank");
    }

    @Test
    public void validate_invalidRouteStructure_reportsBlankDuplicateAndUnknownIds() {
        ChapterDefinition chapter = new ChapterDefinition("chapter", "Chapter", List.of("missing", " "));
        RouteDefinition invalid = route("route", chapter, chapter, new ChapterDefinition(" ", "Empty", List.of()));

        GuideValidationResult result = GuideValidator.validate(List.of(), List.of(invalid, route("route"), route(" ")));

        assertErrorsContain(result, "Duplicate route ID: route", "Route ID must not be blank", "duplicate chapter ID",
            "chapter ID must not be blank", "requires at least one chapter", "requires at least one task",
            "unknown task ID 'missing'", "unknown task ID ' '");
    }

    @Test
    public void validate_taskRepeatedInSameRoute_rejectsDuplicatesAcrossChapters() {
        TaskDefinition task = task("first").build();
        ChapterDefinition start = new ChapterDefinition("start", "Start", List.of("first", "first"));
        ChapterDefinition finish = new ChapterDefinition("finish", "Finish", List.of("first"));
        RouteDefinition route = route("route", start, finish);
        RouteDefinition otherRoute = route("other", new ChapterDefinition("start", "Start", List.of("first")));

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of(route, otherRoute));

        assertEquals(List.of("Route 'route', chapter 'start': duplicate task ID 'first'",
                         "Route 'route', chapter 'finish': duplicate task ID 'first'"),
            result.getErrors());
    }

    @Test
    public void validate_nestedMissingTaskReferences_reportsPrerequisiteAndCompletionReferences() {
        TaskDefinition task = task("first")
            .prerequisites(new AnyOfRequirement(List.of(new TaskCompletedRequirement("missing-prerequisite"))))
            .completion(new AllOfRequirement(List.of(new TaskCompletedRequirement("missing-completion"))))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "unknown task ID 'missing-prerequisite'", "unknown task ID 'missing-completion'");
    }

    @Test
    public void validate_selfDependency_reportsDirectCycle() {
        TaskDefinition task = task("first").prerequisites(new TaskCompletedRequirement("first")).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertEquals(List.of("Task dependency cycle blocks: first"), result.getErrors());
    }

    @Test
    public void validate_nestedPrerequisiteAndCompletionDependencies_reportsTransitiveCycle() {
        TaskDefinition first = task("first").prerequisites(new TaskCompletedRequirement("second")).build();
        TaskDefinition second = task("second").completion(new TaskCompletedRequirement("third")).build();
        TaskDefinition third = task("third")
            .prerequisites(new AllOfRequirement(List.of(new AnyOfRequirement(List.of(new TaskCompletedRequirement("first"))))))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(first, second, third), List.of());

        assertEquals(List.of("Task dependency cycle blocks: first, second, third"), result.getErrors());
    }

    @Test
    public void getErrors_sourceListChanges_preservesValidationResult() {
        List<String> errors = new ArrayList<>(List.of("Missing task"));
        GuideValidationResult result = new GuideValidationResult(errors);

        errors.clear();

        assertEquals(List.of("Missing task"), result.getErrors());
    }

    private static TaskDefinition.Builder task(String taskId) {
        return TaskDefinition.builder(taskId, "Task " + taskId, TaskCategory.UNLOCK)
            .completion(new ManualRequirement());
    }

    private static RouteDefinition route(String routeId, ChapterDefinition... chapters) {
        return RouteDefinition.builder(routeId, "Test route", "Test data").chapters(List.of(chapters)).build();
    }

    private static StepDefinition.Builder step(StepType type) {
        return StepDefinition.builder(type, "Test step");
    }

    private static void assertErrorsContain(GuideValidationResult result, String... expectedErrors) {
        assertFalse(result.isValid());
        for (String message : expectedErrors) {
            assertTrue("Missing '" + message + "' in " + result.getErrors(),
                result.getErrors().stream().anyMatch(error -> error.contains(message)));
        }
    }
}
