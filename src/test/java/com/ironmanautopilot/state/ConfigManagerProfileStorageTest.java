package com.ironmanautopilot.state;

import static com.ironmanautopilot.IronmanAutopilotConfig.CONFIG_GROUP;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class ConfigManagerProfileStorageTest {
    private static final String PROFILE_A = "profile-a";
    private static final String PROFILE_B = "profile-b";
    private static final String KEY = "snapshot";

    private final InMemoryRSProfileConfig config = new InMemoryRSProfileConfig();
    private final ConfigManagerProfileStorage storage = new ConfigManagerProfileStorage(config);

    @Test
    void storage_switchingProfiles_readsWritesAndUnsetsOnlyTheActiveProfile() {
        config.activeProfile = PROFILE_A;
        storage.write(KEY, "first");
        config.activeProfile = PROFILE_B;
        assertEquals(Optional.empty(), storage.read(KEY));
        storage.write(KEY, "second");
        assertEquals(Optional.of("second"), storage.read(KEY));

        config.activeProfile = PROFILE_A;
        assertEquals(Optional.of("first"), storage.read(KEY));
        storage.unset(KEY);

        assertEquals(Optional.empty(), storage.read(KEY));
        config.activeProfile = PROFILE_B;
        assertEquals(Optional.of("second"), storage.read(KEY));
    }

    @Test
    void storage_withoutActiveProfile_returnsEmptyAndLeavesExistingDataIntact() {
        config.activeProfile = PROFILE_A;
        storage.write(KEY, "saved");
        config.activeProfile = null;

        Optional<String> value = storage.read(KEY);
        storage.write(KEY, "unsaved");
        storage.unset(KEY);

        assertEquals(Optional.empty(), value);
        config.activeProfile = PROFILE_A;
        assertEquals(Optional.of("saved"), storage.read(KEY));
    }

    private static final class InMemoryRSProfileConfig implements ConfigManagerProfileStorage.RSProfileConfig {
        private final Map<String, Map<String, String>> profiles = new HashMap<>();
        private String activeProfile;

        @Override
        public String getRSProfileKey() {
            return activeProfile;
        }

        @Override
        public String getRSProfileConfiguration(String group, String key) {
            assertEquals(CONFIG_GROUP, group);
            return valuesForActiveProfile().get(key);
        }

        @Override
        public void setRSProfileConfiguration(String group, String key, String value) {
            assertEquals(CONFIG_GROUP, group);
            valuesForActiveProfile().put(key, value);
        }

        @Override
        public void unsetRSProfileConfiguration(String group, String key) {
            assertEquals(CONFIG_GROUP, group);
            valuesForActiveProfile().remove(key);
        }

        private Map<String, String> valuesForActiveProfile() {
            return profiles.computeIfAbsent(Objects.requireNonNull(activeProfile), profile -> new HashMap<>());
        }
    }
}
