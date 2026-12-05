package com.ironmanautopilot.data;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TeleportSpell;
import com.ironmanautopilot.overlay.highlight.TeleportSpellWidgets;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class CatalogTravelMetadataTest {
    private static final int MIN_TOTAL_ENRICHED_STEPS = 160;

    @Test
    void bundledCatalog_travelMetadata_validatesAndProvidesBroadCoverage() {
        GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());
        GuideValidationResult validation = GuideValidator.validate(catalog.getAllTasks(), catalog.getAllRoutes());

        assertTrue(validation.isValid(), () -> "Validation errors: " + validation.getErrors());

        int enrichedSteps = 0;

        for (TaskDefinition task : catalog.getAllTasks()) {
            assertValidTravelMetadata(task.getTeleportSpells(), task.getTeleportItemIds());

            for (StepDefinition step : task.getSteps()) {
                assertValidTravelMetadata(step.getTeleportSpells(), step.getTeleportItemIds());

                if (!step.getTeleportSpells().isEmpty() || !step.getTeleportItemIds().isEmpty()) {
                    enrichedSteps++;
                }
            }
        }

        int totalEnrichedSteps = enrichedSteps;
        assertTrue(
            totalEnrichedSteps >= MIN_TOTAL_ENRICHED_STEPS,
            () -> "Expected at least " + MIN_TOTAL_ENRICHED_STEPS + " enriched steps, found " + totalEnrichedSteps);
    }

    @ParameterizedTest
    @CsvSource({
        "data/tasks/ch1-early-game.json, 50",
        "data/tasks/ch2-mid-game.json, 70",
        "data/tasks/ch3-late-game.json, 25",
        "data/tasks/suggestions-pack.json, 15"
    })
    void taskResource_travelMetadata_enrichesExpectedStepCount(String resourcePath, int minimumEnrichedSteps)
        throws Exception {
        GuideJsonCodec codec = new GuideJsonCodec(new GsonBuilder().create());
        InputStream stream = CatalogTravelMetadataTest.class.getClassLoader().getResourceAsStream(resourcePath);
        assertNotNull(stream, () -> "Missing classpath resource " + resourcePath);

        List<TaskDefinition> tasks;
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            tasks = codec.readTasks(reader);
        }

        int enrichedSteps = 0;

        for (TaskDefinition task : tasks) {
            for (StepDefinition step : task.getSteps()) {
                if (!step.getTeleportSpells().isEmpty() || !step.getTeleportItemIds().isEmpty()) {
                    enrichedSteps++;
                }
            }
        }

        int finalCount = enrichedSteps;
        assertTrue(
            finalCount >= minimumEnrichedSteps,
            () -> "Expected at least " + minimumEnrichedSteps + " enriched steps in " + resourcePath
                + ", found " + finalCount);
    }

    private static void assertValidTravelMetadata(
        Iterable<TeleportSpell> spells,
        Iterable<Integer> itemIds) {
        for (TeleportSpell spell : spells) {
            assertNotEquals(0, TeleportSpellWidgets.componentId(spell));
        }

        for (Integer itemId : itemIds) {
            assertTrue(itemId != null && itemId > 0, () -> "Teleport item ID must be positive: " + itemId);
        }
    }
}
