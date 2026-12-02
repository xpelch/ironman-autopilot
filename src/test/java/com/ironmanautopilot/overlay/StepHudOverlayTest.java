package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Dimension;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class StepHudOverlayTest {
    private static final String INITIAL_STEP = "Train Mining";
    private static final String NEXT_STEP = "Return to town";

    private final OverlaySessionFixture fixture = new OverlaySessionFixture(
        task("supplies")
            .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 100, "Coins")))
            .steps(List.of(
                StepDefinition.builder(StepType.SKILL_UNTIL, INITIAL_STEP)
                    .skill(Skill.MINING).targetLevel(10).build(),
                StepDefinition.builder(StepType.NOTE, NEXT_STEP).build()))
            .build(),
        Map.of(ItemID.COINS, 40));

    @ParameterizedTest
    @CsvSource({"false, true", "true, false"})
    void render_hiddenOrMissingSnapshot_returnsNull(boolean visible, boolean hasSnapshot) {
        if (hasSnapshot) {
            fixture.publishInitialSnapshot();
        }
        StepHudOverlay overlay = overlay(visible);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            assertTrue(graphics.text().isEmpty());
            assertTrue(overlay.getPanelComponent().getChildren().isEmpty());
        }
    }

    @Test
    void render_unsyncedBankWithMissingItems_drawsStepHintAndSyncNotice() {
        fixture.publishInitialSnapshot();
        StepHudOverlay overlay = overlay(true);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNotNull(overlay.render(graphics.graphics()));

            assertEquals(List.of("Ironman Autopilot", "Task supplies", INITIAL_STEP,
                "Progress: 1 / 10 Mining", "Coins: 40/100 (bank: 0)", "Open bank to sync"),
                renderedLines(graphics));
        }
    }

    @Test
    void render_afterBankSyncAndStepChange_replacesAllStalePanelLines() {
        fixture.publishInitialSnapshot();
        StepHudOverlay overlay = overlay(true);
        AutopilotSnapshot initial = fixture.session.getLatestSnapshot().orElseThrow();
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
        }
        fixture.syncBank(Map.of(ItemID.COINS, 300));
        fixture.session.advanceStep("supplies", 0);
        assertNotSame(initial, fixture.session.getLatestSnapshot().orElseThrow());

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNotNull(overlay.render(graphics.graphics()));

            assertEquals(List.of("Ironman Autopilot", "Task supplies", NEXT_STEP,
                "Coins: 40/100 (bank: 300)"), renderedLines(graphics));
            assertEquals(4, overlay.getPanelComponent().getChildren().size());
        }
    }

    private StepHudOverlay overlay(boolean visible) {
        StepHudOverlay overlay = new StepHudOverlay(new IronmanAutopilotConfig() {
            @Override
            public boolean showStepHudOverlay() {
                return visible;
            }
        }, fixture.session);
        overlay.setPreferredSize(new Dimension(280, 0));
        return overlay;
    }

    private static List<String> renderedLines(RecordingGraphics graphics) {
        return graphics.text().stream().distinct().collect(Collectors.toList());
    }
}
