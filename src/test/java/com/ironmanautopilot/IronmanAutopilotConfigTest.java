package com.ironmanautopilot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import org.junit.jupiter.api.Test;

final class IronmanAutopilotConfigTest {
    @Test
    void activeRouteId_defaultValue_resolvesBundledRoute() {
        IronmanAutopilotConfig config = new IronmanAutopilotConfig() { };
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());

        assertEquals("bruhsailer", config.activeRouteId());
        assertEquals("BRUHsailer Route (Adapted)", catalog.findRoute(config.activeRouteId()).orElseThrow().getName());
    }
}
