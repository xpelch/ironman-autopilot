package com.ironmanautopilot;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.model.RouteDefinition;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class IronmanAutopilotConfigTest {
    @Test
    void activeRouteId_defaultValue_resolvesBundledRoute() {
        IronmanAutopilotConfig config = new IronmanAutopilotConfig() { };
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());

        Optional<RouteDefinition> route = catalog.findRoute(config.activeRouteId());

        assertTrue(route.isPresent(), () -> "Missing bundled route '" + config.activeRouteId() + "'");
    }
}
