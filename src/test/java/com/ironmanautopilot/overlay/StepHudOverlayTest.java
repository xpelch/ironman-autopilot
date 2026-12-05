package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.ui.theme.OsrsTheme.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Dimension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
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

    @Test
    void render_sameSnapshotWithNewPlayerLocation_refreshesDistanceAndKeepsReferenceNotes() {
        WorldLocation target = new WorldLocation(3200, 3200, 0);
        OverlaySessionFixture quest = new OverlaySessionFixture(task("quest")
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Finish quest")
                .quest(Quest.WATERFALL_QUEST).worldPoint(target).locationHint("West bank")
                .tips(List.of("Check supplies", "Bring coins")).build())).build());
        quest.publishInitialSnapshot();
        AutopilotSession session = mock(AutopilotSession.class);
        when(session.getLatestSnapshot()).thenReturn(quest.session.getLatestSnapshot());
        when(session.getCurrentAccountState()).thenReturn(
            AccountState.builder().playerLocation(new WorldLocation(3205, 3203, 0)).build());
        StepHudOverlay overlay = overlay(true, session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            assertEquals(List.of("Ironman Autopilot", "Task quest", "Finish quest", "Execute step", "West bank",
                "Check supplies", "5 tiles away", "Head to quest start, then follow in Quest Helper"), renderedLines(graphics));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_ORANGE, "Ironman Autopilot")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_ORANGE, "Task quest")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_YELLOW, "Finish quest")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_QUEST_BLUE, "West bank")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_TEXT, "Check supplies")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_MUTED, "5 tiles away")));
        }

        when(session.getCurrentAccountState()).thenReturn(AccountState.builder().playerLocation(target).build());
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            assertTrue(renderedLines(graphics).contains("Arrived"));
            assertFalse(renderedLines(graphics).contains("5 tiles away"));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_GREEN, "Arrived")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_GREEN, "Execute step")));
        }

        when(session.getCurrentAccountState()).thenReturn(
            AccountState.builder().playerLocation(new WorldLocation(3200, 3200, 1)).build());
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            assertTrue(renderedLines(graphics).contains("Different plane"));
            assertFalse(renderedLines(graphics).contains("Arrived"));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_AMBER, "Different plane")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_QUEST_BLUE, "Travel to destination")));
        }

        when(session.getCurrentAccountState()).thenReturn(AccountState.builder().build());
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            assertFalse(renderedLines(graphics).contains("Different plane"));
        }
    }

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

            assertEquals(List.of("Ironman Autopilot", "Task supplies", INITIAL_STEP, "Execute step",
                "Progress: 1 / 10 Mining", "Coins: 40/100 (bank: 0)", "Open bank to sync"),
                renderedLines(graphics));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_RED, "Coins: 40/100 (bank: 0)")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_AMBER, "Open bank to sync")));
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

            assertEquals(List.of("Ironman Autopilot", "Task supplies", NEXT_STEP, "Prep: withdraw items from bank",
                "Coins: 40/100 (bank: 300)"), renderedLines(graphics));
            assertEquals(5, overlay.getPanelComponent().getChildren().size());
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_AMBER, "Prep: withdraw items from bank")));
        }
    }

    private StepHudOverlay overlay(boolean visible) {
        return overlay(visible, fixture.session);
    }

    private static StepHudOverlay overlay(boolean visible, AutopilotSession session) {
        StepHudOverlay overlay = new StepHudOverlay(new IronmanAutopilotConfig() {
            @Override
            public boolean showStepHudOverlay() {
                return visible;
            }
        }, session);
        overlay.setPreferredSize(new Dimension(280, 0));
        return overlay;
    }

    private static List<String> renderedLines(RecordingGraphics graphics) {
        return graphics.text().stream().distinct().collect(Collectors.toList());
    }
}
