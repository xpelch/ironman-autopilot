package com.ironmanautopilot.data;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.api.Test;

final class GuideItemCoverageTest {
    private static final int MINIMUM_TASKS_WITH_ITEMS = 125;
    private static final int GRAND_TREE_UNLOCK_LOGS = 3;
    private final GuideCatalog catalog = GuideRepository.loadFromClasspath(new GsonBuilder().create());

    @Test
    void validate_bundledCatalog_passesGuideValidation() {
        GuideValidationResult validation = GuideValidator.validate(catalog.getAllTasks(), catalog.getAllRoutes());

        assertTrue(validation.isValid(), () -> String.join("\n", validation.getErrors()));
    }

    @Test
    void enlightenedJourney_strongholdUnlock_listsMagicLogsInTaskAndStep() {
        TaskDefinition journey = catalog.getTask("quest_enlightened_journey");
        StepDefinition unlock = journey.getSteps().stream()
            .filter(step -> step.getCompletion()
                .filter(VarbitRequirement.class::isInstance)
                .map(VarbitRequirement.class::cast)
                .map(requirement -> requirement.getVarbitId() == VarbitID.ZEP_MULTI_GNO)
                .orElse(false))
            .findFirst().orElseThrow();

        assertUnlockLogs(journey.getRecommendedItems());
        assertUnlockLogs(unlock.getItems());
    }

    @Test
    void recommendedItems_bundledCatalog_coversMostTasks() {
        long covered = catalog.getAllTasks().stream()
            .filter(task -> !task.getRecommendedItems().isEmpty())
            .count();

        assertTrue(covered >= MINIMUM_TASKS_WITH_ITEMS, () -> "Only " + covered + " tasks recommend items");
    }

    @Test
    void itemRequirements_bundledTasksAndSteps_havePositiveIdsQuantitiesAndLabels() {
        for (TaskDefinition task : catalog.getAllTasks()) {
            assertValidItems(task.getId(), task.getRecommendedItems());
            for (StepDefinition step : task.getSteps()) {
                assertValidItems(task.getId() + " / " + step.getDescription(), step.getItems());
            }
        }
    }

    private static void assertUnlockLogs(List<ItemRequirement> items) {
        assertTrue(items.stream().anyMatch(item -> item.getItemId() == ItemID.MAGIC_LOGS
            && item.getQuantity() == GRAND_TREE_UNLOCK_LOGS && !item.getLabel().orElse("").isBlank()),
            "The Grand Tree unlock needs three labelled magic logs");
    }

    private static void assertValidItems(String location, List<ItemRequirement> items) {
        for (ItemRequirement item : items) {
            assertTrue(item.getItemId() > 0, () -> location + " has invalid item ID " + item.getItemId());
            assertTrue(item.getQuantity() > 0, () -> location + " has invalid quantity for item " + item.getItemId());
            assertTrue(!item.getLabel().orElse("").isBlank(), () -> location + " needs a label for item " + item.getItemId());
        }
    }
}
