package com.ironmanautopilot.state;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class InMemoryProfileStorage implements ProfileStorage {
    private final Map<String, String> values = new HashMap<>();

    @Override
    public Optional<String> read(String key) {
        return Optional.ofNullable(values.get(key));
    }

    @Override
    public void write(String key, String value) {
        values.put(key, value);
    }

    @Override
    public void unset(String key) {
        values.remove(key);
    }
}
