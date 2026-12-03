package com.ironmanautopilot.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

final class GuideJsonObject {
    private final JsonObject fields;

    GuideJsonObject(JsonElement value) {
        if (!value.isJsonObject()) {
            throw new JsonParseException("Expected an object");
        }

        fields = value.getAsJsonObject();
    }

    String requiredString(String name) {
        return required(name, GuideJsonObject::string);
    }

    int requiredInt(String name) {
        return required(name, GuideJsonObject::integer);
    }

    <Value> Value required(String name, Function<JsonElement, Value> readValue) {
        return optional(name, readValue)
            .orElseThrow(() -> new JsonParseException("Missing field '" + name + "'"));
    }

    <Value> Optional<Value> optional(String name, Function<JsonElement, Value> readValue) {
        if (!fields.has(name)) {
            return Optional.empty();
        }

        JsonElement value = fields.get(name);

        try {
            if (value.isJsonNull()) {
                throw new JsonParseException("Expected a non-null value");
            }
            return Optional.of(readValue.apply(value));
        } catch (JsonParseException | IllegalArgumentException exception) {
            throw new JsonParseException("Field '" + name + "': " + exception.getMessage(), exception);
        }
    }

    <Value> List<Value> requiredArray(String name, Function<JsonElement, Value> readValue) {
        return required(name, value -> array(value, readValue));
    }

    <Value> List<Value> optionalArray(String name, Function<JsonElement, Value> readValue) {
        return optional(name, value -> array(value, readValue)).orElseGet(List::of);
    }

    static <Value> List<Value> array(JsonElement value, Function<JsonElement, Value> readValue) {
        if (!value.isJsonArray()) {
            throw new JsonParseException("Expected an array");
        }

        List<Value> result = new ArrayList<>();
        for (JsonElement entry : value.getAsJsonArray()) {
            try {
                if (entry.isJsonNull()) {
                    throw new JsonParseException("Expected a non-null value");
                }
                result.add(readValue.apply(entry));
            } catch (JsonParseException | IllegalArgumentException exception) {
                throw new JsonParseException("Array index " + result.size() + ": " + exception.getMessage(), exception);
            }
        }

        return List.copyOf(result);
    }

    static String string(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new JsonParseException("Expected a string");
        }

        return value.getAsString();
    }

    static int integer(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new JsonParseException("Expected an integer");
        }

        try {
            return value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new JsonParseException("Expected a 32-bit integer", exception);
        }
    }

    static boolean bool(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new JsonParseException("Expected a boolean");
        }

        return value.getAsBoolean();
    }

    static <Value extends Enum<Value>> Value enumValue(JsonElement value, Function<String, Value> fromName) {
        String name = string(value);

        try {
            return fromName.apply(name);
        } catch (IllegalArgumentException exception) {
            throw new JsonParseException("Unknown enum value '" + name + "'", exception);
        }
    }
}
