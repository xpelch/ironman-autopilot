package com.ironmanautopilot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import org.junit.jupiter.api.Test;

final class IronmanAutopilotConfigTest {
    @Test
    void guidanceConfig_defaultValues_enableNavigationBankAndWidgetChannels() {
        IronmanAutopilotConfig config = new IronmanAutopilotConfig() { };

        assertTrue(config.showStepHudOverlay());
        assertTrue(config.showBuiltInPath());
        assertTrue(config.showMinimapGuidance());
        assertTrue(config.showBankFilterTab());
        assertTrue(config.showWidgetHighlights());
        assertEquals("showStepHudOverlay", IronmanAutopilotConfig.KEY_SHOW_STEP_HUD_OVERLAY);
        assertEquals("showBuiltInPath", IronmanAutopilotConfig.KEY_SHOW_BUILT_IN_PATH);
        assertEquals("showMinimapGuidance", IronmanAutopilotConfig.KEY_SHOW_MINIMAP_GUIDANCE);
        assertEquals("showBankFilterTab", IronmanAutopilotConfig.KEY_SHOW_BANK_FILTER_TAB);
        assertEquals("showWidgetHighlights", IronmanAutopilotConfig.KEY_SHOW_WIDGET_HIGHLIGHTS);
    }

    @Test
    void guidanceConfig_defaultValues_enableBothChannels() {
        IronmanAutopilotConfig config = new IronmanAutopilotConfig() { };

        assertTrue(config.showHintArrow());
        assertTrue(config.showWorldMapPin());
        assertEquals("showHintArrow", IronmanAutopilotConfig.KEY_SHOW_HINT_ARROW);
        assertEquals("showWorldMapPin", IronmanAutopilotConfig.KEY_SHOW_WORLD_MAP_PIN);
    }

    @Test
    void activeRouteId_defaultValue_resolvesBundledRoute() {
        IronmanAutopilotConfig config = new IronmanAutopilotConfig() { };
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());

        assertEquals("bruhsailer", config.activeRouteId());
        assertEquals("BRUHsailer Route (Adapted)", catalog.findRoute(config.activeRouteId()).orElseThrow().getName());
    }
}
