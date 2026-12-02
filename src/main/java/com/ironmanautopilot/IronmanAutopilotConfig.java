package com.ironmanautopilot;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(IronmanAutopilotConfig.CONFIG_GROUP)
public interface IronmanAutopilotConfig extends Config {
    String CONFIG_GROUP = "ironman-autopilot";
    String KEY_ACTIVE_ROUTE_ID = "activeRouteId";
    String KEY_ENABLE_SHORTEST_PATH = "enableShortestPathInterop";
    String KEY_INCLUDE_ALMOST_READY = "includeAlmostReadySuggestions";
    boolean DEFAULT_INCLUDE_ALMOST_READY = true;

    @ConfigItem(
        keyName = KEY_ACTIVE_ROUTE_ID,
        name = "Active route",
        description = "The ID of the guide route to follow",
        position = 0
    )
    default String activeRouteId() {
        return "bruhsailer-ch1";
    }

    @ConfigItem(
        keyName = KEY_ENABLE_SHORTEST_PATH,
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
        keyName = KEY_INCLUDE_ALMOST_READY,
        name = "Almost-ready suggestions",
        description = "Include tasks with one remaining prerequisite in suggestions",
        position = 3
    )
    default boolean includeAlmostReadySuggestions() {
        return DEFAULT_INCLUDE_ALMOST_READY;
    }
}
