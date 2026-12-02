package com.ironmanautopilot.state;

import static com.ironmanautopilot.IronmanAutopilotConfig.CONFIG_GROUP;

import com.google.inject.Inject;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

@Slf4j
public final class ConfigManagerProfileStorage implements ProfileStorage {
    private final RSProfileConfig config;

    @Inject
    public ConfigManagerProfileStorage(ConfigManager configManager) {
        this(new RuneLiteRSProfileConfig(configManager));
    }

    ConfigManagerProfileStorage(RSProfileConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    @Override
    public Optional<String> read(String key) {
        Objects.requireNonNull(key, "key");

        if (config.getRSProfileKey() == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(config.getRSProfileConfiguration(CONFIG_GROUP, key));
    }

    @Override
    public void write(String key, String value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");

        if (config.getRSProfileKey() == null) {
            log.debug("Skipped saving Ironman Autopilot profile data because no RuneScape profile is active");
            return;
        }

        config.setRSProfileConfiguration(CONFIG_GROUP, key, value);
    }

    @Override
    public void unset(String key) {
        Objects.requireNonNull(key, "key");

        if (config.getRSProfileKey() == null) {
            log.debug("Skipped clearing Ironman Autopilot profile data because no RuneScape profile is active");
            return;
        }

        config.unsetRSProfileConfiguration(CONFIG_GROUP, key);
    }

    // RuneLite's ConfigManager has a private constructor and loads RS profiles from disk.
    interface RSProfileConfig {
        String getRSProfileKey();

        String getRSProfileConfiguration(String group, String key);

        void setRSProfileConfiguration(String group, String key, String value);

        void unsetRSProfileConfiguration(String group, String key);
    }

    private static final class RuneLiteRSProfileConfig implements RSProfileConfig {
        private final ConfigManager manager;

        private RuneLiteRSProfileConfig(ConfigManager manager) {
            this.manager = Objects.requireNonNull(manager, "configManager");
        }

        @Override
        public String getRSProfileKey() {
            return manager.getRSProfileKey();
        }

        @Override
        public String getRSProfileConfiguration(String group, String key) {
            return manager.getRSProfileConfiguration(group, key);
        }

        @Override
        public void setRSProfileConfiguration(String group, String key, String value) {
            manager.setRSProfileConfiguration(group, key, value);
        }

        @Override
        public void unsetRSProfileConfiguration(String group, String key) {
            manager.unsetRSProfileConfiguration(group, key);
        }
    }
}
