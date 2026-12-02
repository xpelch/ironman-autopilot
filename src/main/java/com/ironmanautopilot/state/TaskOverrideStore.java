package com.ironmanautopilot.state;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.HashSet;
import java.util.Set;

public final class TaskOverrideStore {
    static final String KEY = "taskOverrides";
    private static final String MANUAL_COMPLETED_TASK_IDS = "manualCompletedTaskIds";
    private static final String SKIPPED_TASK_IDS = "skippedTaskIds";

    private final ProfileJson profileJson;

    public TaskOverrideStore(ProfileStorage storage, Gson baseGson) {
        profileJson = new ProfileJson(storage, baseGson);
    }

    public TaskOverrideState load() {
        return profileJson.load(KEY, TaskOverrideStore::decode).orElseGet(TaskOverrideState::empty);
    }

    public void save(TaskOverrideState state) {
        JsonObject value = new JsonObject();
        value.add(MANUAL_COMPLETED_TASK_IDS, encodeTaskIds(state.getManualCompletedTaskIds()));
        value.add(SKIPPED_TASK_IDS, encodeTaskIds(state.getSkippedTaskIds()));
        profileJson.save(KEY, value);
    }

    public void clear() {
        profileJson.clear(KEY);
    }

    private static TaskOverrideState decode(JsonObject value) {
        return new TaskOverrideState(
            decodeTaskIds(value.get(MANUAL_COMPLETED_TASK_IDS)),
            decodeTaskIds(value.get(SKIPPED_TASK_IDS)));
    }

    private static Set<String> decodeTaskIds(JsonElement value) {
        if (value == null || !value.isJsonArray()) {
            throw new JsonParseException("Expected a list of task IDs");
        }

        Set<String> taskIds = new HashSet<>();

        for (JsonElement entry : value.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new JsonParseException("Expected a string task ID");
            }

            taskIds.add(entry.getAsString());
        }

        return taskIds;
    }

    private static JsonArray encodeTaskIds(Set<String> taskIds) {
        JsonArray entries = new JsonArray();
        taskIds.stream().sorted().forEach(entries::add);

        return entries;
    }
}
