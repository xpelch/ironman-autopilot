package com.ironmanautopilot.data;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.Requirement;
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
import java.util.Set;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

public final class GuideValidatorTest {
    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void validate_nonPositiveTeleportItems_rejectsTaskAndStep(int itemId) {
        TaskDefinition task = task("first").teleportItemIds(Set.of(itemId))
            .steps(List.of(step(StepType.NOTE).teleportItemIds(Set.of(itemId)).build())).build();
        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());
        assertEquals(2, result.getErrors().stream().filter(error -> error.contains("teleportItemIds must be positive")).count());
    }

    @Test
    void validate_positiveTeleportItems_acceptsTaskAndStep() {
        TaskDefinition task = task("first").teleportItemIds(Set.of(1))
            .steps(List.of(step(StepType.NOTE).teleportItemIds(Set.of(2)).build())).build();
        assertTrue(GuideValidator.validate(List.of(task), List.of()).isValid());
    }
    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\t"})
    void validate_blankSummary_rejectsMetadata(String blank) {
        TaskDefinition task = task("first").summary(blank).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "summary must not be blank");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "\t"})
    void validate_blankTip_rejectsMetadata(String blank) {
        TaskDefinition task = task("first")
            .steps(List.of(step(StepType.NOTE).tips(List.of(blank)).build())).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "tips must not contain blank strings");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "http://oldschool.runescape.wiki/w/Travel", "https://example.org/w/Travel",
        "https://oldschool.runescape.wiki/w/", "https://oldschool.runescape.wiki/w/?q=foo",
        "https://oldschool.runescape.wiki/w/Travel%ZZ", "https://oldschool.runescape.wiki/w/Travel guide",
        "https://oldschool.runescape.wiki/w/Travel\tguide", "https://oldschool.runescape.wiki/w/Travel\u00a0guide"})
    void validate_invalidWikiUrl_rejectsMetadata(String url) {
        TaskDefinition task = task("first").wikiUrl(url).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "wikiUrl must reference an OSRS Wiki page");
    }

    @Test
    void validate_validMetadata_acceptsGuide() {
        TaskDefinition task = task("first").summary("Unlocks travel").wikiUrl("https://oldschool.runescape.wiki/w/Travel")
            .steps(List.of(step(StepType.NOTE).tips(List.of("Check supplies")).build())).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertTrue(result.isValid());
    }

    @Test
    void validate_validGuide_acceptsAllStepTypes() {
        WorldLocation location = new WorldLocation(3200, 3200, 0);
        ItemRequirement item = new ItemRequirement(ItemID.COINS, 1);
        TaskDefinition firstTask = task("first").build();
        TaskDefinition secondTask = task("second")
            .prerequisites(new TaskCompletedRequirement("first"))
            .steps(List.of(
                step(StepType.GO_TO).worldPoint(location).radius(2).build(),
                step(StepType.TALK_TO_NPC).npcIds(List.of(1)).build(),
                step(StepType.INTERACT_OBJECT).objectIds(List.of(2)).build(),
                step(StepType.WITHDRAW_BANK).items(List.of(item)).build(),
                step(StepType.BUY_SHOP).npcIds(List.of(1)).items(List.of(item)).build(),
                step(StepType.DO_QUEST).quest(Quest.WATERFALL_QUEST)
                    .worldPoint(location).npcIds(List.of(NpcID.HANS)).objectIds(List.of(ObjectID.WELL)).build(),
                step(StepType.SKILL_UNTIL).skill(Skill.THIEVING).targetLevel(99).build(),
                step(StepType.NOTE).build()))
            .build();
        RouteDefinition route = route("route", new ChapterDefinition("chapter", "Chapter", List.of("first", "second")));

        GuideValidationResult result = GuideValidator.validate(List.of(firstTask, secondTask), List.of(route));

        assertTrue(result.isValid(), () -> result.getErrors().toString());
    }

    @Test
    void validate_duplicateAndBlankTaskIds_reportsInvalidTasks() {
        TaskDefinition firstTask = task("first").build();
        TaskDefinition blankTask = TaskDefinition.builder(" ", " ", TaskCategory.UNLOCK)
            .completion(new ManualRequirement())
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(firstTask, firstTask, blankTask), List.of());

        assertErrorsContain(result, "Duplicate task ID: first", "Task ID must not be blank", "title must not be blank");
    }

    @Test
    void validate_outOfRangeValues_reportsInvalidRequirementsAndSteps() {
        TaskDefinition task = task("first")
            .estimatedMinutes(-1)
            .impactWeight(-1)
            .prerequisites(new AllOfRequirement(List.of(
                new SkillRequirement(Skill.THIEVING, 100),
                new VarpRequirement(-1, 0),
                new VarbitRequirement(-1, 0))))
            .steps(List.of(
                step(StepType.TALK_TO_NPC).npcIds(List.of(NpcID.HANS)).radius(-1).build(),
                step(StepType.SKILL_UNTIL).skill(Skill.THIEVING).targetLevel(100).build()))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(
            result,
            "estimatedMinutes must be non-negative",
            "impactWeight must be non-negative",
            "level must be between 1 and 99",
            "varpId must be non-negative",
            "varbitId must be non-negative",
            "radius must be non-negative",
            "targetLevel must be between 1 and 99");
    }

    @ParameterizedTest(name = "zero {0} ID is accepted")
    @MethodSource("zeroGameIdTasks")
    void validate_zeroGameId_acceptsBoundaryValue(String gameIdKind, TaskDefinition task) {
        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertTrue(result.isValid(), () -> result.getErrors().toString());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("repeatableCompletionCases")
    void validate_repeatableTask_requiresInGameCompletion(
        String description, Requirement completion, boolean valid) {
        TaskDefinition task = task("repeatable").repeatable(true).completion(completion).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertEquals(valid, result.isValid(), () -> description + ": " + result.getErrors());
        if (!valid) {
            assertErrorsContain(result, "repeatable task completion must be satisfiable from game state");
        }
    }

    private static Stream<Arguments> repeatableCompletionCases() {
        Requirement manual = new ManualRequirement();
        Requirement inGame = new VarbitRequirement(VarbitID.ZAFF_LAST_CLAIMED, 1);
        Requirement mandatoryManual = new AllOfRequirement(List.of(manual, inGame));
        Requirement optionalManual = new AnyOfRequirement(List.of(manual, inGame));

        return Stream.of(
            Arguments.of("manual only", manual, false),
            Arguments.of("all of requires manual", mandatoryManual, false),
            Arguments.of("any of can avoid manual", optionalManual, true),
            Arguments.of("any of has only manual paths", new AnyOfRequirement(List.of(manual, mandatoryManual)), false),
            Arguments.of("all of can avoid nested manual", new AllOfRequirement(List.of(inGame, optionalManual)), true));
    }

    @Test
    void validate_varbitMaxBelowMin_rejectsRange() {
        TaskDefinition task = task("invalid-range").completion(new VarbitRequirement(VarbitID.MISC_APPROVAL, 127, 126))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "maxValue must be greater than or equal to minValue");
    }

    private static Stream<Arguments> zeroGameIdTasks() {
        ItemRequirement zeroItem = new ItemRequirement(ItemID.MCANNONREMAINS, 1);

        return Stream.of(
            Arguments.of(
                "item",
                task("zero-item")
                    .completion(new ItemQuantityRequirement(RequirementType.ITEM_OWNED, ItemID.MCANNONREMAINS, 1))
                    .recommendedItems(List.of(zeroItem))
                    .build()),
            Arguments.of(
                "NPC",
                task("zero-npc")
                    .steps(List.of(step(StepType.TALK_TO_NPC)
                        .npcIds(List.of(NpcID.FARMING_TOOLS_LEPRECHAUN))
                        .build()))
                    .build()),
            Arguments.of(
                "object",
                task("zero-object")
                    .steps(List.of(step(StepType.INTERACT_OBJECT)
                        .objectIds(List.of(ObjectID.MCANNONREMAINS_MULTILOC))
                        .build()))
                    .build()));
    }

    @Test
    void validate_negativeGameIds_rejectsNpcAndObjectIds() {
        TaskDefinition task = task("first")
            .steps(List.of(
                step(StepType.TALK_TO_NPC).npcIds(List.of(-1)).build(),
                step(StepType.INTERACT_OBJECT).objectIds(List.of(-1)).build()))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertEquals(
            List.of(
                "Task 'first': step 1: npcIds must be non-negative",
                "Task 'first': step 2: objectIds must be non-negative"),
            result.getErrors());
    }

    @ParameterizedTest(name = "empty ANY_OF {0} is invalid")
    @MethodSource("emptyAlternativeGroups")
    void validate_emptyAnyOf_rejectsGroupAtAnyDepth(String placement, Requirement requirement) {
        TaskDefinition task = task("first").prerequisites(requirement).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertEquals(List.of("Task 'first': prerequisites: ANY_OF requires at least one condition"), result.getErrors());
    }

    @Test
    void validate_emptyAnyOfInCompletion_reportsCompletionContext() {
        Requirement nestedEmpty = new AllOfRequirement(List.of(new AnyOfRequirement(List.of())));
        TaskDefinition task = task("first").completion(nestedEmpty).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertEquals(List.of("Task 'first': completion: ANY_OF requires at least one condition"), result.getErrors());
    }

    private static Stream<Arguments> emptyAlternativeGroups() {
        Requirement emptyGroup = new AnyOfRequirement(List.of());

        return Stream.of(
            Arguments.of("at the top level", emptyGroup),
            Arguments.of("nested inside ALL_OF", new AllOfRequirement(List.of(emptyGroup))),
            Arguments.of("nested inside ALL_OF and ANY_OF",
                new AllOfRequirement(List.of(new AnyOfRequirement(List.of(emptyGroup))))));
    }

    @Test
    void validate_skillLevelZero_reportsPrerequisiteContext() {
        TaskDefinition task = task("first").prerequisites(new SkillRequirement(Skill.THIEVING, 0)).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertEquals(List.of("Task 'first': prerequisites: level must be between 1 and 99"), result.getErrors());
    }

    @Test
    void validate_skillLevelOne_acceptsMinimum() {
        TaskDefinition task = task("first").prerequisites(new SkillRequirement(Skill.THIEVING, 1)).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertTrue(result.isValid(), () -> result.getErrors().toString());
    }

    @Test
    void validate_stepsMissingRequiredFields_reportsEachMissingField() {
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
    void validate_invalidRouteStructure_reportsBlankDuplicateAndUnknownIds() {
        ChapterDefinition chapter = new ChapterDefinition("chapter", "Chapter", List.of("missing", " "));
        RouteDefinition invalid = route("route", chapter, chapter, new ChapterDefinition(" ", "Empty", List.of()));

        GuideValidationResult result = GuideValidator.validate(List.of(), List.of(invalid, route("route"), route(" ")));

        assertErrorsContain(result, "Duplicate route ID: route", "Route ID must not be blank", "duplicate chapter ID",
            "chapter ID must not be blank", "requires at least one chapter", "requires at least one task",
            "unknown task ID 'missing'", "unknown task ID ' '");
    }

    @ParameterizedTest(name = "route name [{0}] is blank")
    @ValueSource(strings = {"", " \t"})
    void validate_blankRouteName_reportsRouteContext(String name) {
        TaskDefinition task = task("first").build();
        ChapterDefinition chapter = new ChapterDefinition("start", "Start", List.of(task.getId()));
        RouteDefinition route = RouteDefinition.builder("route", name, "Test data").chapters(List.of(chapter)).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of(route));

        assertEquals(List.of("Route 'route': name must not be blank"), result.getErrors());
    }

    @ParameterizedTest(name = "chapter title [{0}] is blank")
    @ValueSource(strings = {"", " \t"})
    void validate_blankChapterTitle_reportsChapterContext(String title) {
        TaskDefinition task = task("first").build();
        RouteDefinition route = route("route", new ChapterDefinition("start", title, List.of(task.getId())));

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of(route));

        assertEquals(List.of("Route 'route', chapter 'start': title must not be blank"), result.getErrors());
    }

    @Test
    void validate_taskRepeatedInSameRoute_rejectsDuplicatesAcrossChapters() {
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
    void validate_nestedMissingTaskReferences_reportsPrerequisiteAndCompletionReferences() {
        TaskDefinition task = task("first")
            .prerequisites(new AnyOfRequirement(List.of(new TaskCompletedRequirement("missing-prerequisite"))))
            .completion(new AllOfRequirement(List.of(new TaskCompletedRequirement("missing-completion"))))
            .steps(List.of(step(StepType.NOTE)
                .completion(new AnyOfRequirement(List.of(new TaskCompletedRequirement("missing-step-completion"))))
                .build()))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(
            result,
            "unknown task ID 'missing-prerequisite'",
            "unknown task ID 'missing-completion'",
            "unknown task ID 'missing-step-completion'");
    }

    @Test
    void validate_invalidStepCompletion_reportsStepContext() {
        TaskDefinition task = task("first").steps(List.of(
            step(StepType.NOTE).completion(new VarbitRequirement(-1, 1)).build())).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertErrorsContain(result, "Task 'first': step 1: completion: varbitId must be non-negative");
    }

    @Test
    void validate_selfDependency_reportsDirectCycle() {
        TaskDefinition task = task("first").prerequisites(new TaskCompletedRequirement("first")).build();

        GuideValidationResult result = GuideValidator.validate(List.of(task), List.of());

        assertEquals(List.of("Task dependency cycle blocks: first"), result.getErrors());
    }

    @Test
    void validate_nestedPrerequisiteAndCompletionDependencies_reportsTransitiveCycle() {
        TaskDefinition first = task("first").prerequisites(new TaskCompletedRequirement("second")).build();
        TaskDefinition second = task("second").completion(new TaskCompletedRequirement("third")).build();
        TaskDefinition third = task("third")
            .steps(List.of(step(StepType.NOTE)
                .completion(new AllOfRequirement(List.of(new AnyOfRequirement(List.of(new TaskCompletedRequirement("first"))))))
                .build()))
            .build();

        GuideValidationResult result = GuideValidator.validate(List.of(first, second, third), List.of());

        assertEquals(List.of("Task dependency cycle blocks: first, second, third"), result.getErrors());
    }

    @Test
    void getErrors_sourceListChanges_preservesValidationResult() {
        List<String> errors = new ArrayList<>(List.of("Missing task"));
        GuideValidationResult result = new GuideValidationResult(errors);

        errors.clear();

        assertEquals(List.of("Missing task"), result.getErrors());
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
            assertTrue(
                result.getErrors().stream().anyMatch(error -> error.contains(message)),
                () -> "Missing '" + message + "' in " + result.getErrors());
        }
    }
}
