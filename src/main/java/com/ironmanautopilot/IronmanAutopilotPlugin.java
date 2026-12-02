package com.ironmanautopilot;

import com.google.inject.Provides;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

@Slf4j
@PluginDescriptor(
    name = "Ironman Autopilot",
    description = "Guided Ironman route progression and live account-state task suggestions",
    tags = {"ironman", "guide", "progression"}
)
public final class IronmanAutopilotPlugin extends Plugin {
    @Override
    protected void startUp() {
        log.debug("Ironman Autopilot started");
    }

    @Override
    protected void shutDown() {
        log.debug("Ironman Autopilot stopped");
    }

    @Provides
    IronmanAutopilotConfig provideConfig(ConfigManager configManager) {
        return configManager.getConfig(IronmanAutopilotConfig.class);
    }
}
