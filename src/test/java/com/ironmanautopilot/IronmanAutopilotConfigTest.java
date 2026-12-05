package com.ironmanautopilot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import org.junit.jupiter.api.Test;

final class IronmanAutopilotConfigTest {
    @Test
    void guidanceConfig_defaultValues_enableV3Channels() {
        IronmanAutopilotConfig config = new IronmanAutopilotConfig() { };
        assertTrue(config.showBuiltInPath());
        assertTrue(config.showMinimapGuidance());
        assertTrue(config.showBankFilterTab());
        assertTrue(config.showWidgetHighlights());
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
