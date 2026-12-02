package com.ironmanautopilot.state;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class ProfileJson {
    private static final int MAX_CONTAINER_DEPTH = 2;

    private final ProfileStorage storage;
    private final Gson gson;

    ProfileJson(ProfileStorage storage, Gson baseGson) {
        this.storage = Objects.requireNonNull(storage, "storage");
        gson = Objects.requireNonNull(baseGson, "baseGson").newBuilder().create();
    }

    <Value> Optional<Value> load(String key, Function<JsonObject, Value> decode) {
        Optional<String> stored = storage.read(key);

        if (stored.isEmpty() || stored.get().isBlank()) {
            log.debug("No Ironman Autopilot profile data for {}", key);
            return Optional.empty();
        }

        try (JsonReader reader = gson.newJsonReader(new StringReader(stored.get()))) {
            reader.setLenient(false);
            JsonObject value = readObject(reader, MAX_CONTAINER_DEPTH);

            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new JsonParseException("Expected a single JSON object");
            }

            return Optional.of(decode.apply(value));
        } catch (IOException | JsonParseException | IllegalArgumentException | IllegalStateException exception) {
            log.debug("Discarded invalid Ironman Autopilot profile data for {}", key);
            return Optional.empty();
        }
    }

    void save(String key, JsonObject value) {
        storage.write(key, gson.toJson(value));
    }

    void clear(String key) {
        storage.unset(key);
    }

    private JsonObject readObject(JsonReader reader, int containersRemaining) throws IOException {
        requireContainerDepth(containersRemaining);
        JsonObject value = new JsonObject();
        reader.beginObject();

        while (reader.hasNext()) {
            String name = reader.nextName();
            if (value.has(name)) {
                throw new JsonParseException("Duplicate profile JSON field");
            }

            value.add(name, readValue(reader, containersRemaining - 1));
        }

        reader.endObject();
        return value;
    }

    private JsonArray readArray(JsonReader reader, int containersRemaining) throws IOException {
        requireContainerDepth(containersRemaining);
        JsonArray value = new JsonArray();
        reader.beginArray();

        while (reader.hasNext()) {
            value.add(readValue(reader, containersRemaining - 1));
        }

        reader.endArray();
        return value;
    }

    private JsonElement readValue(JsonReader reader, int containersRemaining) throws IOException {
        switch (reader.peek()) {
            case BEGIN_OBJECT:
                return readObject(reader, containersRemaining);
            case BEGIN_ARRAY:
                return readArray(reader, containersRemaining);
            default:
                return gson.getAdapter(JsonElement.class).read(reader);
        }
    }

    private static void requireContainerDepth(int containersRemaining) {
        if (containersRemaining <= 0) {
            throw new JsonParseException("Profile JSON is nested too deeply");
        }
    }
}
