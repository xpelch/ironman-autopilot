package com.ironmanautopilot.data;

import com.google.gson.Gson;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.MalformedJsonException;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AllQuestsRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.CombatLevelRequirement;
import com.ironmanautopilot.model.CombinedSkillRequirement;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.RouteDefinition;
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
import java.io.IOException;
import java.io.Reader;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import lombok.Getter;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

public final class GuideJsonCodec {
    private final Gson gson;

    public GuideJsonCodec(Gson baseGson) {
        gson = Objects.requireNonNull(baseGson, "baseGson").newBuilder()
            .registerTypeAdapter(Requirement.class, (JsonDeserializer<Requirement>)
                (value, type, context) -> readRequirement(value, context))
            .registerTypeAdapter(StepDefinition.class, (JsonDeserializer<StepDefinition>)
                (value, type, context) -> readStep(value, context))
            .registerTypeAdapter(WorldLocation.class, (JsonDeserializer<WorldLocation>)
                (value, type, context) -> readLocation(value))
            .registerTypeAdapter(Skill.class, (JsonDeserializer<Skill>)
                (value, type, context) -> GuideJsonObject.enumValue(value, Skill::valueOf))
            .registerTypeAdapter(Quest.class, (JsonDeserializer<Quest>)
                (value, type, context) -> GuideJsonObject.enumValue(value, Quest::valueOf))
            .registerTypeAdapter(QuestState.class, (JsonDeserializer<QuestState>)
                (value, type, context) -> GuideJsonObject.enumValue(value, QuestState::valueOf))
            .create();
    }

    public List<TaskDefinition> readTasks(Reader input) {
        return read(input, value -> GuideJsonObject.array(value, this::readTask));
    }

    public RouteDefinition readRoute(Reader input) {
        return read(input, GuideJsonCodec::readRouteDefinition);
    }

    Manifest readManifest(Reader input) {
        return read(input, value -> {
            GuideJsonObject fields = new GuideJsonObject(value);

            return new Manifest(
                fields.requiredArray("taskFiles", GuideJsonObject::string),
                fields.requiredArray("routeFiles", GuideJsonObject::string));
        });
    }

    private <Value> Value read(Reader input, Function<JsonElement, Value> decode) {
        JsonReader reader = gson.newJsonReader(Objects.requireNonNull(input, "input"));
        reader.setLenient(false);

        try {
            JsonElement root = gson.getAdapter(JsonElement.class).read(reader);

            requireEndOfDocument(reader);

            return decode.apply(root);
        } catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException exception) {
            throw new GuideDataException("Invalid guide JSON: " + exception.getMessage(), exception);
        }
    }

    private static void requireEndOfDocument(JsonReader reader) throws IOException {
        try {
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new JsonParseException("Unexpected trailing data after root document");
            }
        } catch (MalformedJsonException exception) {
            throw new JsonParseException(
                "Unexpected trailing data after root document: " + exception.getMessage(),
                exception);
        }
    }

    private TaskDefinition readTask(JsonElement value) {
        GuideJsonObject fields = new GuideJsonObject(value);
        TaskCategory category = fields.required(
            "category",
            entry -> GuideJsonObject.enumValue(entry, TaskCategory::valueOf));
        TaskDefinition.Builder builder = TaskDefinition.builder(
            fields.requiredString("id"),
            fields.requiredString("title"),
            category);

        fields.optional("estimatedMinutes", GuideJsonObject::integer).ifPresent(builder::estimatedMinutes);
        fields.optional("summary", GuideJsonObject::string).ifPresent(builder::summary);
        fields.optional("wikiUrl", GuideJsonObject::string).ifPresent(builder::wikiUrl);
        fields.optional("impactWeight", GuideJsonObject::integer).ifPresent(builder::impactWeight);
        fields.optional("repeatable", GuideJsonObject::bool).ifPresent(builder::repeatable);
        fields.optional("prerequisites", entry -> gson.fromJson(entry, Requirement.class))
            .ifPresent(builder::prerequisites);

        return builder
            .tags(Set.copyOf(fields.optionalArray("tags", entry -> GuideJsonObject.enumValue(entry, TaskTag::valueOf))))
            .teleportSpells(new LinkedHashSet<>(fields.optionalArray("teleportSpells", entry -> GuideJsonObject.enumValue(entry, TeleportSpell::valueOf))))
            .teleportItemIds(new LinkedHashSet<>(fields.optionalArray("teleportItemIds", GuideJsonObject::integer)))
            .completion(fields.required("completion", entry -> gson.fromJson(entry, Requirement.class)))
            .recommendedItems(fields.optionalArray("recommendedItems", GuideJsonCodec::readItem))
            .steps(fields.optionalArray("steps", entry -> gson.fromJson(entry, StepDefinition.class)))
            .build();
    }

    private static RouteDefinition readRouteDefinition(JsonElement value) {
        GuideJsonObject fields = new GuideJsonObject(value);

        return RouteDefinition.builder(
                fields.requiredString("id"),
                fields.requiredString("name"),
                fields.requiredString("source"))
            .chapters(fields.requiredArray("chapters", GuideJsonCodec::readChapter))
            .build();
    }

    private static ChapterDefinition readChapter(JsonElement value) {
        GuideJsonObject fields = new GuideJsonObject(value);

        return new ChapterDefinition(
            fields.requiredString("id"),
            fields.requiredString("title"),
            fields.requiredArray("taskIds", GuideJsonObject::string));
    }

    private static Requirement readRequirement(JsonElement value, JsonDeserializationContext context) {
        GuideJsonObject fields = new GuideJsonObject(value);
        RequirementType type = fields.required(
            "type",
            entry -> GuideJsonObject.enumValue(entry, RequirementType::valueOf));

        switch (type) {
            case SKILL:
                return new SkillRequirement(
                    fields.required("skill", entry -> context.deserialize(entry, Skill.class)),
                    fields.requiredInt("level"));
            case COMBAT_LEVEL:
                return new CombatLevelRequirement(fields.requiredInt("level"));
            case COMBINED_SKILL:
                return new CombinedSkillRequirement(
                    fields.requiredArray("skills", entry -> context.deserialize(entry, Skill.class)),
                    fields.requiredInt("level"));
            case ALL_QUESTS:
                return new AllQuestsRequirement();
            case QUEST:
                return new QuestRequirement(
                    fields.required("quest", entry -> context.deserialize(entry, Quest.class)),
                    fields.required("state", entry -> context.deserialize(entry, QuestState.class)));
            case VARBIT:
                return new VarbitRequirement(
                    fields.requiredInt("varbitId"),
                    fields.requiredInt("minValue"),
                    fields.optional("maxValue", GuideJsonObject::integer).orElse(null));
            case VARP:
                return new VarpRequirement(fields.requiredInt("varpId"), fields.requiredInt("minValue"));
            case ITEM_INVENTORY:
            case ITEM_BANK:
            case ITEM_OWNED:
                return new ItemQuantityRequirement(type, fields.requiredInt("itemId"), fields.requiredInt("quantity"));
            case TASK_COMPLETED:
                return new TaskCompletedRequirement(fields.requiredString("taskId"));
            case ALL_OF:
                return new AllOfRequirement(fields.requiredArray(
                    "conditions",
                    entry -> context.deserialize(entry, Requirement.class)));
            case ANY_OF:
                return new AnyOfRequirement(fields.requiredArray(
                    "conditions",
                    entry -> context.deserialize(entry, Requirement.class)));
            case MANUAL:
                return new ManualRequirement();
            default:
                throw new JsonParseException("Unsupported requirement type '" + type + "'");
        }
    }

    private static StepDefinition readStep(JsonElement value, JsonDeserializationContext context) {
        GuideJsonObject fields = new GuideJsonObject(value);
        StepType type = fields.required("type", entry -> GuideJsonObject.enumValue(entry, StepType::valueOf));
        StepDefinition.Builder builder = StepDefinition.builder(type, fields.requiredString("description"));

        fields.optional("worldPoint", entry -> context.<WorldLocation>deserialize(entry, WorldLocation.class))
            .ifPresent(builder::worldPoint);
        fields.optional("action", GuideJsonObject::string).ifPresent(builder::action);
        fields.optional("quest", entry -> context.<Quest>deserialize(entry, Quest.class)).ifPresent(builder::quest);
        fields.optional("skill", entry -> context.<Skill>deserialize(entry, Skill.class)).ifPresent(builder::skill);
        fields.optional("radius", GuideJsonObject::integer).ifPresent(builder::radius);
        fields.optional("targetLevel", GuideJsonObject::integer).ifPresent(builder::targetLevel);
        fields.optional("locationHint", GuideJsonObject::string).ifPresent(builder::locationHint);
        fields.optional("completion", entry -> context.<Requirement>deserialize(entry, Requirement.class))
            .ifPresent(builder::completion);

        return builder
            .npcIds(fields.optionalArray("npcIds", GuideJsonObject::integer))
            .teleportSpells(new LinkedHashSet<>(fields.optionalArray("teleportSpells", entry -> GuideJsonObject.enumValue(entry, TeleportSpell::valueOf))))
            .teleportItemIds(new LinkedHashSet<>(fields.optionalArray("teleportItemIds", GuideJsonObject::integer)))
            .dialogHints(fields.optionalArray("dialogHints", GuideJsonObject::string))
            .tips(fields.optionalArray("tips", GuideJsonObject::string))
            .objectIds(fields.optionalArray("objectIds", GuideJsonObject::integer))
            .items(fields.optionalArray("items", GuideJsonCodec::readItem))
            .build();
    }

    private static WorldLocation readLocation(JsonElement value) {
        GuideJsonObject fields = new GuideJsonObject(value);

        return new WorldLocation(fields.requiredInt("x"), fields.requiredInt("y"), fields.requiredInt("plane"));
    }

    private static ItemRequirement readItem(JsonElement value) {
        GuideJsonObject fields = new GuideJsonObject(value);
        int itemId = fields.requiredInt("itemId");
        int quantity = fields.requiredInt("quantity");
        Optional<String> label = fields.optional("label", GuideJsonObject::string);

        return label.map(text -> new ItemRequirement(itemId, quantity, text))
            .orElseGet(() -> new ItemRequirement(itemId, quantity));
    }

    @Getter
    static final class Manifest {
        private final List<String> taskFiles;
        private final List<String> routeFiles;

        private Manifest(List<String> taskFiles, List<String> routeFiles) {
            this.taskFiles = List.copyOf(taskFiles);
            this.routeFiles = List.copyOf(routeFiles);
        }
    }
}
