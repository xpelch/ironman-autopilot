package com.ironmanautopilot.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.model.TeleportSpell;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.model.WorldLocation;
import java.io.StringReader;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

final class GuideJsonCodecTest {
    private static final String REQUIRED_TASK_FIELDS = "\"id\":\"test\",\"title\":\"Test\",\"category\":\"QUEST\"";
    private static final String MANUAL_COMPLETION = "\"completion\":{\"type\":\"MANUAL\"}";

    private final GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());

    @Test
    void readTasks_travelMetadata_preservesOrderOnTasksAndSteps() {
        String metadata = "\"teleportSpells\":[\"VARROCK_TELEPORT\",\"HOME_TELEPORT\"],\"teleportItemIds\":[2,1,2]";
        TaskDefinition task = readTask(MANUAL_COMPLETION + "," + metadata
            + ",\"steps\":[{\"type\":\"NOTE\",\"description\":\"Travel\"," + metadata + "}]");
        List<TeleportSpell> spells = List.of(TeleportSpell.VARROCK_TELEPORT, TeleportSpell.HOME_TELEPORT);
        assertEquals(spells, List.copyOf(task.getTeleportSpells()));
        assertEquals(spells, List.copyOf(task.getSteps().get(0).getTeleportSpells()));
        assertEquals(List.of(2, 1), List.copyOf(task.getTeleportItemIds()));
        assertEquals(List.of(2, 1), List.copyOf(task.getSteps().get(0).getTeleportItemIds()));
    }

    @Test
    void readTasks_invalidTravelMetadata_rejectsTasksAndSteps() {
        for (String metadata : List.of("\"teleportSpells\":[\"UNKNOWN\"]", "\"teleportItemIds\":[\"invalid\"]")) {
            assertThrows(GuideDataException.class, () -> readTask(MANUAL_COMPLETION + "," + metadata));
            assertThrows(GuideDataException.class, () -> readTask(MANUAL_COMPLETION
                + ",\"steps\":[{\"type\":\"NOTE\",\"description\":\"Travel\"," + metadata + "}]"));
        }
    }

    @Test
    void readTasks_nestedRequirements_preservesTypesValuesAndChildOrder() {
        String requirements = String.join(",",
            "{\"type\":\"SKILL\",\"skill\":\"MINING\",\"level\":10}",
            "{\"type\":\"QUEST\",\"quest\":\"WATERFALL_QUEST\",\"state\":\"FINISHED\"}",
            "{\"type\":\"VARBIT\",\"varbitId\":1,\"minValue\":5}",
            "{\"type\":\"VARP\",\"varpId\":2,\"minValue\":7}",
            "{\"type\":\"ITEM_INVENTORY\",\"itemId\":" + ItemID.COINS + ",\"quantity\":1}",
            "{\"type\":\"ITEM_BANK\",\"itemId\":" + ItemID.BRONZE_AXE + ",\"quantity\":2}",
            "{\"type\":\"ITEM_OWNED\",\"itemId\":" + ItemID.TINDERBOX + ",\"quantity\":3}",
            "{\"type\":\"TASK_COMPLETED\",\"taskId\":\"first\"}",
            "{\"type\":\"ANY_OF\",\"conditions\":[{\"type\":\"MANUAL\"},"
                + "{\"type\":\"SKILL\",\"skill\":\"FISHING\",\"level\":4}]}");

        TaskDefinition task = readTask("\"completion\":{\"type\":\"ALL_OF\",\"conditions\":[" + requirements + "]}");

        AllOfRequirement completion = assertInstanceOf(AllOfRequirement.class, task.getCompletion());
        List<Requirement> conditions = completion.getConditions();
        assertEquals(List.of(
            RequirementType.SKILL,
            RequirementType.QUEST,
            RequirementType.VARBIT,
            RequirementType.VARP,
            RequirementType.ITEM_INVENTORY,
            RequirementType.ITEM_BANK,
            RequirementType.ITEM_OWNED,
            RequirementType.TASK_COMPLETED,
            RequirementType.ANY_OF), requirementTypes(conditions));

        SkillRequirement mining = assertInstanceOf(SkillRequirement.class, conditions.get(0));
        assertEquals(Skill.MINING, mining.getSkill());
        assertEquals(10, mining.getLevel());

        QuestRequirement quest = assertInstanceOf(QuestRequirement.class, conditions.get(1));
        assertEquals(Quest.WATERFALL_QUEST, quest.getQuest());
        assertEquals(QuestState.FINISHED, quest.getState());

        VarbitRequirement varbit = assertInstanceOf(VarbitRequirement.class, conditions.get(2));
        assertEquals(1, varbit.getVarbitId());
        assertEquals(5, varbit.getMinValue());

        VarpRequirement varp = assertInstanceOf(VarpRequirement.class, conditions.get(3));
        assertEquals(2, varp.getVarpId());
        assertEquals(7, varp.getMinValue());

        assertItemQuantity(conditions.get(4), ItemID.COINS, 1);
        assertItemQuantity(conditions.get(5), ItemID.BRONZE_AXE, 2);
        assertItemQuantity(conditions.get(6), ItemID.TINDERBOX, 3);
        assertEquals("first", assertInstanceOf(TaskCompletedRequirement.class, conditions.get(7)).getTaskId());

        AnyOfRequirement alternatives = assertInstanceOf(AnyOfRequirement.class, conditions.get(8));
        List<Requirement> children = alternatives.getConditions();
        assertEquals(List.of(RequirementType.MANUAL, RequirementType.SKILL), requirementTypes(children));
        assertInstanceOf(ManualRequirement.class, children.get(0));
        SkillRequirement fishing = assertInstanceOf(SkillRequirement.class, children.get(1));
        assertEquals(Skill.FISHING, fishing.getSkill());
        assertEquals(4, fishing.getLevel());
    }

    @Test
    void readTasks_fullTask_preservesAllMetadata() {
        String fields = String.join(",",
            "\"tags\":[\"ACTIVE\",\"MILESTONE\"]",
            "\"estimatedMinutes\":23",
            "\"summary\":\"Unlocks travel\"",
            "\"wikiUrl\":\"https://oldschool.runescape.wiki/w/Travel\"",
            "\"impactWeight\":60",
            "\"prerequisites\":{\"type\":\"VARP\",\"varpId\":2,\"minValue\":4}",
            MANUAL_COMPLETION,
            "\"recommendedItems\":[{\"itemId\":" + ItemID.COINS + ",\"quantity\":50,\"label\":\"Travel money\"}]",
            "\"steps\":[{\"type\":\"NOTE\",\"description\":\"Check off the task\"}]");

        TaskDefinition task = readTask(fields);

        assertEquals("test", task.getId());
        assertEquals("Test", task.getTitle());
        assertEquals(TaskCategory.QUEST, task.getCategory());
        assertEquals(Set.of(TaskTag.ACTIVE, TaskTag.MILESTONE), task.getTags());
        assertEquals(23, task.getEstimatedMinutes());
        assertEquals(Optional.of("Unlocks travel"), task.getSummary());
        assertEquals(Optional.of("https://oldschool.runescape.wiki/w/Travel"), task.getWikiUrl());
        assertEquals(60, task.getImpactWeight());
        VarpRequirement prerequisites = assertInstanceOf(VarpRequirement.class, task.getPrerequisites());
        assertEquals(2, prerequisites.getVarpId());
        assertEquals(4, prerequisites.getMinValue());
        assertInstanceOf(ManualRequirement.class, task.getCompletion());
        assertEquals(List.of(new ItemRequirement(ItemID.COINS, 50, "Travel money")), task.getRecommendedItems());
        assertEquals(1, task.getSteps().size());
        assertEquals(StepType.NOTE, task.getSteps().get(0).getType());
        assertEquals("Check off the task", task.getSteps().get(0).getDescription());
        assertEquals(Optional.empty(), task.getSteps().get(0).getCompletion());
        assertEquals(List.of(), task.getSteps().get(0).getTips());
    }

    @Test
    void readTasks_minimalTask_appliesDefaultsToOmittedFields() {
        TaskDefinition task = readTask(MANUAL_COMPLETION);

        assertEquals("test", task.getId());
        assertEquals("Test", task.getTitle());
        assertEquals(TaskCategory.QUEST, task.getCategory());
        assertEquals(Set.of(), task.getTags());
        assertEquals(Optional.empty(), task.getSummary());
        assertEquals(Optional.empty(), task.getWikiUrl());
        assertEquals(0, task.getEstimatedMinutes());
        assertEquals(0, task.getImpactWeight());
        AllOfRequirement prerequisites = assertInstanceOf(AllOfRequirement.class, task.getPrerequisites());
        assertEquals(List.of(), prerequisites.getConditions());
        assertInstanceOf(ManualRequirement.class, task.getCompletion());
        assertEquals(List.of(), task.getRecommendedItems());
        assertEquals(List.of(), task.getSteps());
    }

    @Test
    void readTasks_populatedSteps_preservesStepFields() {
        String steps = String.join(",",
            "{\"type\":\"GO_TO\",\"description\":\"Walk west\",\"worldPoint\":{\"x\":3200,\"y\":3210,\"plane\":2},"
                + "\"radius\":4,\"locationHint\":\"West bank\",\"tips\":[\"Bring coins\",\"Check supplies\"]}",
            "{\"type\":\"TALK_TO_NPC\",\"description\":\"Talk to Hans\",\"npcIds\":[" + NpcID.HANS + "],"
                + "\"dialogHints\":[\"Hello\",\"Goodbye\"]}",
            "{\"type\":\"INTERACT_OBJECT\",\"description\":\"Inspect the well\",\"objectIds\":["
                + ObjectID.WELL + "," + ObjectID.BANKBOOTH + "," + ObjectID.WELL + "],\"action\":\"Inspect\"}",
            "{\"type\":\"SKILL_UNTIL\",\"description\":\"Train Mining\",\"skill\":\"MINING\",\"targetLevel\":12}",
            "{\"type\":\"DO_QUEST\",\"description\":\"Finish Waterfall Quest\",\"quest\":\"WATERFALL_QUEST\","
                + "\"worldPoint\":{\"x\":3200,\"y\":3210,\"plane\":2},\"npcIds\":[" + NpcID.HANS
                + "],\"objectIds\":[" + ObjectID.WELL + "]}",
            "{\"type\":\"WITHDRAW_BANK\",\"description\":\"Withdraw supplies\",\"items\":[{\"itemId\":"
                + ItemID.COINS + ",\"quantity\":25},{\"itemId\":" + ItemID.TINDERBOX + ",\"quantity\":2}]}");

        List<StepDefinition> decoded = readTask(MANUAL_COMPLETION + ",\"steps\":[" + steps + "]").getSteps();

        assertEquals(List.of(
            StepType.GO_TO,
            StepType.TALK_TO_NPC,
            StepType.INTERACT_OBJECT,
            StepType.SKILL_UNTIL,
            StepType.DO_QUEST,
            StepType.WITHDRAW_BANK), decoded.stream().map(StepDefinition::getType).collect(Collectors.toList()));

        StepDefinition travel = decoded.get(0);
        assertEquals("Walk west", travel.getDescription());
        assertEquals(Optional.of(new WorldLocation(3200, 3210, 2)), travel.getWorldPoint());
        assertEquals(4, travel.getRadius());
        assertEquals(Optional.of("West bank"), travel.getLocationHint());
        assertEquals(List.of("Bring coins", "Check supplies"), travel.getTips());

        StepDefinition talk = decoded.get(1);
        assertEquals(Set.of(NpcID.HANS), talk.getNpcIds());
        assertEquals(List.of("Hello", "Goodbye"), talk.getDialogHints());

        StepDefinition interact = decoded.get(2);
        assertEquals(List.of(ObjectID.WELL, ObjectID.BANKBOOTH), List.copyOf(interact.getObjectIds()));
        assertEquals(Optional.of("Inspect"), interact.getAction());

        StepDefinition train = decoded.get(3);
        assertEquals(Optional.of(Skill.MINING), train.getSkill());
        assertEquals(12, train.getTargetLevel());

        assertEquals(Optional.of(Quest.WATERFALL_QUEST), decoded.get(4).getQuest());
        assertEquals(Optional.of(new WorldLocation(3200, 3210, 2)), decoded.get(4).getWorldPoint());
        assertEquals(Set.of(NpcID.HANS), decoded.get(4).getNpcIds());
        assertEquals(Set.of(ObjectID.WELL), decoded.get(4).getObjectIds());
        assertEquals(
            List.of(new ItemRequirement(ItemID.COINS, 25), new ItemRequirement(ItemID.TINDERBOX, 2)),
            decoded.get(5).getItems());
    }

    @Test
    void readTasks_stepCompletion_decodesRequirement() {
        String steps = "[{\"type\":\"NOTE\",\"description\":\"Finish the diary\","
            + "\"completion\":{\"type\":\"VARBIT\",\"varbitId\":4458,\"minValue\":1}}]";

        StepDefinition step = readTask(MANUAL_COMPLETION + ",\"steps\":" + steps).getSteps().get(0);

        VarbitRequirement completion = assertInstanceOf(VarbitRequirement.class, step.getCompletion().orElseThrow());
        assertEquals(4458, completion.getVarbitId());
        assertEquals(1, completion.getMinValue());
    }

    @Test
    void readTasks_trailingRootData_rejectsDocument() {
        StringReader input = new StringReader("[] {}");

        GuideDataException exception = assertThrows(GuideDataException.class, () -> codec.readTasks(input));

        assertTrue(
            exception.getMessage().contains("Unexpected trailing data after root document"),
            exception::getMessage);
    }

    @ParameterizedTest(name = "malformed task field {0} reports its context")
    @MethodSource("malformedTaskFields")
    void readTasks_malformedFields_reportsFieldAndIndexContext(String scenario, String fields, String expectedContext) {
        GuideDataException exception = assertThrows(GuideDataException.class, () -> readTask(fields));

        assertTrue(exception.getMessage().contains("Array index 0:"), exception::getMessage);
        assertTrue(exception.getMessage().contains(expectedContext), exception::getMessage);
    }

    private static Stream<Arguments> malformedTaskFields() {
        return Stream.of(
            Arguments.of("non-string summary", MANUAL_COMPLETION + ",\"summary\":5", "Field 'summary': Expected a string"),
            Arguments.of("non-string wikiUrl", MANUAL_COMPLETION + ",\"wikiUrl\":false", "Field 'wikiUrl': Expected a string"),
            Arguments.of("non-string tip", MANUAL_COMPLETION + ",\"steps\":[{\"type\":\"NOTE\",\"description\":\"Note\",\"tips\":[5]}]",
                "Field 'tips': Array index 0: Expected a string"),
            Arguments.of("non-array tips", MANUAL_COMPLETION + ",\"steps\":[{\"type\":\"NOTE\",\"description\":\"Note\",\"tips\":\"Note\"}]",
                "Field 'tips': Expected an array"),
            Arguments.of(
                "missing completion",
                "\"steps\":[]",
                "Missing field 'completion'"),
            Arguments.of(
                "quoted integer",
                MANUAL_COMPLETION + ",\"estimatedMinutes\":\"5\"",
                "Field 'estimatedMinutes': Expected an integer"),
            Arguments.of(
                "explicit null optional field",
                MANUAL_COMPLETION + ",\"impactWeight\":null",
                "Field 'impactWeight': Expected a non-null value"),
            Arguments.of(
                "object in place of an array",
                MANUAL_COMPLETION + ",\"steps\":{}",
                "Field 'steps': Expected an array"),
            Arguments.of(
                "null array entry",
                MANUAL_COMPLETION + ",\"tags\":[\"ACTIVE\",null]",
                "Field 'tags': Array index 1: Expected a non-null value"),
            Arguments.of(
                "overflowing integer",
                MANUAL_COMPLETION + ",\"estimatedMinutes\":2147483648",
                "Field 'estimatedMinutes': Expected a 32-bit integer"),
            Arguments.of(
                "fractional quantity",
                "\"completion\":{\"type\":\"ITEM_BANK\",\"itemId\":" + ItemID.COINS + ",\"quantity\":1.5}",
                "Field 'completion': Field 'quantity': Expected a 32-bit integer"),
            Arguments.of(
                "zero recommended quantity",
                MANUAL_COMPLETION + ",\"recommendedItems\":[{\"itemId\":" + ItemID.COINS + ",\"quantity\":0}]",
                "Field 'recommendedItems': Array index 0: Field 'quantity' must be positive"),
            Arguments.of(
                "negative recommended item ID",
                MANUAL_COMPLETION + ",\"recommendedItems\":[{\"itemId\":-1,\"quantity\":1}]",
                "Field 'recommendedItems': Array index 0: Field 'itemId' must be non-negative"),
            Arguments.of(
                "negative required item ID",
                "\"completion\":{\"type\":\"ITEM_OWNED\",\"itemId\":-1,\"quantity\":1}",
                "Field 'completion': Field 'itemId' must be non-negative"),
            Arguments.of(
                "zero required item quantity",
                "\"completion\":{\"type\":\"ITEM_OWNED\",\"itemId\":" + ItemID.COINS + ",\"quantity\":0}",
                "Field 'completion': Field 'quantity' must be positive"),
            Arguments.of(
                "invalid world plane",
                MANUAL_COMPLETION + ",\"steps\":[{\"type\":\"GO_TO\",\"description\":\"Walk\","
                    + "\"worldPoint\":{\"x\":0,\"y\":0,\"plane\":4}}]",
                "Field 'steps': Array index 0: Field 'worldPoint': Plane must be between 0 and 3"));
    }

    @Test
    void readRoute_unterminatedJson_rejectsMalformedDocument() {
        StringReader input = new StringReader("{\"id\":");

        GuideDataException exception = assertThrows(GuideDataException.class, () -> codec.readRoute(input));

        assertTrue(exception.getMessage().contains("Invalid guide JSON"), exception::getMessage);
    }

    private TaskDefinition readTask(String fields) {
        return codec.readTasks(new StringReader("[{" + REQUIRED_TASK_FIELDS + "," + fields + "}]")).get(0);
    }

    private static List<RequirementType> requirementTypes(List<Requirement> requirements) {
        return requirements.stream().map(Requirement::getType).collect(Collectors.toList());
    }

    private static void assertItemQuantity(Requirement requirement, int itemId, int quantity) {
        ItemQuantityRequirement item = assertInstanceOf(ItemQuantityRequirement.class, requirement);
        assertEquals(itemId, item.getItemId());
        assertEquals(quantity, item.getQuantity());
    }
}
