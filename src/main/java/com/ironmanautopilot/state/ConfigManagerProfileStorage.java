package com.ironmanautopilot.state;

import static com.ironmanautopilot.IronmanAutopilotConfig.CONFIG_GROUP;

import com.google.inject.Inject;
import java.util.Objects;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;

@Slf4j
public final class ConfigManagerProfileStorage implements ProfileStorage {
    private final ConfigManager configManager;

    @Inject
    public ConfigManagerProfileStorage(ConfigManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "configManager");
    }

    @Override
    public Optional<String> read(String key) {
        Objects.requireNonNull(key, "key");

        if (configManager.getRSProfileKey() == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(configManager.getRSProfileConfiguration(CONFIG_GROUP, key));
    }

    @Override
    public void write(String key, String value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");

        if (configManager.getRSProfileKey() == null) {
            log.debug("Skipped saving Ironman Autopilot profile data because no RuneScape profile is active");
            return;
        }

        configManager.setRSProfileConfiguration(CONFIG_GROUP, key, value);
    }

    @Override
    public void unset(String key) {
        Objects.requireNonNull(key, "key");

        if (configManager.getRSProfileKey() == null) {
            log.debug("Skipped clearing Ironman Autopilot profile data because no RuneScape profile is active");
            return;
        }

        configManager.unsetRSProfileConfiguration(CONFIG_GROUP, key);
    }
}
