package com.ironmanautopilot.state;

import java.util.Optional;

public interface ProfileStorage {
    Optional<String> read(String key);

    void write(String key, String value);

    void unset(String key);
}
