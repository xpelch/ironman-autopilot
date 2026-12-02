package com.ironmanautopilot;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(IronmanAutopilotConfig.CONFIG_GROUP)
public interface IronmanAutopilotConfig extends Config {
    String CONFIG_GROUP = "ironman-autopilot";

    @ConfigItem(
        keyName = "activeRouteId",
        name = "Active route",
        description = "The ID of the guide route to follow",
        position = 0
    )
    default String activeRouteId() {
        return "bruhsailer-ch1";
    }

    @ConfigItem(
        keyName = "enableShortestPathInterop",
        name = "Shortest Path integration",
        description = "Send the active step's destination to the Shortest Path plugin",
        position = 1
    )
    default boolean enableShortestPathInterop() {
        return true;
    }

    @ConfigItem(
        keyName = "showStepHudOverlay",
        name = "Step overlay",
        description = "Show the current step on the game screen",
        position = 2
    )
    default boolean showStepHudOverlay() {
        return true;
    }

    @ConfigItem(
        keyName = "includeAlmostReadySuggestions",
        name = "Almost-ready suggestions",
        description = "Include tasks with one remaining prerequisite in suggestions",
        position = 3
    )
    default boolean includeAlmostReadySuggestions() {
        return true;
    }
}
