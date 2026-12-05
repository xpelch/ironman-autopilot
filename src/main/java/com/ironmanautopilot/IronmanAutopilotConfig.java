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
    String KEY_SHOW_HINT_ARROW = "showHintArrow";
    String KEY_SHOW_WORLD_MAP_PIN = "showWorldMapPin";
    String KEY_SHOW_BUILT_IN_PATH = "showBuiltInPath";
    String KEY_SHOW_MINIMAP_GUIDANCE = "showMinimapGuidance";
    String KEY_SHOW_BANK_FILTER_TAB = "showBankFilterTab";
    String KEY_SHOW_WIDGET_HIGHLIGHTS = "showWidgetHighlights";
    boolean DEFAULT_INCLUDE_ALMOST_READY = true;

    @ConfigItem(
        keyName = KEY_ACTIVE_ROUTE_ID,
        name = "Active route",
        description = "The ID of the guide route to follow",
        position = 0
    )
    default String activeRouteId() {
        return "bruhsailer";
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

    @ConfigItem(
        keyName = KEY_SHOW_HINT_ARROW,
        name = "Show hint arrow",
        description = "Point the yellow hint arrow at the active step's target",
        position = 4
    )
    default boolean showHintArrow() {
        return true;
    }

    @ConfigItem(
        keyName = KEY_SHOW_WORLD_MAP_PIN,
        name = "Show world map pin",
        description = "Mark the active step's destination on the world map",
        position = 5
    )
    default boolean showWorldMapPin() {
        return true;
    }

    @ConfigItem(
        keyName = KEY_SHOW_BUILT_IN_PATH,
        name = "Built-in path",
        description = "Show the built-in path guidance",
        position = 6
    )
    default boolean showBuiltInPath() {
        return true;
    }

    @ConfigItem(
        keyName = KEY_SHOW_MINIMAP_GUIDANCE,
        name = "Minimap guidance",
        description = "Show destination guidance on the minimap",
        position = 7
    )
    default boolean showMinimapGuidance() {
        return true;
    }

    @ConfigItem(
        keyName = KEY_SHOW_BANK_FILTER_TAB,
        name = "Bank filter tab",
        description = "Show the bank preparation filter tab",
        position = 8
    )
    default boolean showBankFilterTab() {
        return true;
    }

    @ConfigItem(
        keyName = KEY_SHOW_WIDGET_HIGHLIGHTS,
        name = "Widget highlights",
        description = "Show guidance highlights on relevant widgets",
        position = 9
    )
    default boolean showWidgetHighlights() {
        return true;
    }
}
