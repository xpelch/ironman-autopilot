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
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Dimension;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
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
        Optional<AutopilotSnapshot> questSnapshot = quest.session.getLatestSnapshot();
        AutopilotSession session = mock(AutopilotSession.class);
        when(session.getViewSnapshot()).thenReturn(new SessionViewSnapshot(
            SessionPhase.SYNCED,
            questSnapshot,
            AccountState.builder().playerLocation(new WorldLocation(3205, 3203, 0)).build()));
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

        when(session.getViewSnapshot()).thenReturn(new SessionViewSnapshot(
            SessionPhase.SYNCED,
            questSnapshot,
            AccountState.builder().playerLocation(target).build()));
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            assertTrue(renderedLines(graphics).contains("Arrived"));
            assertFalse(renderedLines(graphics).contains("5 tiles away"));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_GREEN, "Arrived")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_GREEN, "Execute step")));
        }

        when(session.getViewSnapshot()).thenReturn(new SessionViewSnapshot(
            SessionPhase.SYNCED,
            questSnapshot,
            AccountState.builder().playerLocation(new WorldLocation(3200, 3200, 1)).build()));
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            assertTrue(renderedLines(graphics).contains("Different plane"));
            assertFalse(renderedLines(graphics).contains("Arrived"));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_AMBER, "Different plane")));
            assertTrue(graphics.coloredText().contains(Map.entry(OSRS_QUEST_BLUE, "Travel to destination")));
        }

        when(session.getViewSnapshot()).thenReturn(new SessionViewSnapshot(
            SessionPhase.SYNCED,
            questSnapshot,
            AccountState.builder().build()));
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

    @Test
    void render_guidancePaused_returnsNullAndDrawsNothing() {
        fixture.publishInitialSnapshot();
        fixture.session.setGuidancePaused(true);
        StepHudOverlay overlay = overlay(true);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            assertTrue(graphics.text().isEmpty());
        }
    }

    @Test
    void render_yieldedToQuestHelper_returnsNullAndDrawsNothing() {
        OverlaySessionFixture yieldedFixture = new OverlaySessionFixture(task("quest-yield")
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Continue in Quest Helper")
                .quest(Quest.WATERFALL_QUEST).build())).build());
        yieldedFixture.publishInitialSnapshot();
        assertTrue(yieldedFixture.session.getLatestSnapshot().orElseThrow().isGuidanceYieldedToQuestHelper());
        StepHudOverlay overlay = overlay(true, yieldedFixture.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            assertTrue(graphics.text().isEmpty());
        }
    }

    @Test
    void render_withClientScenePredicate_reflectsLoadedSceneTravelAndExecuteTransitions() {
        WorldLocation target = new WorldLocation(3220, 3200, 0);
        WorldLocation playerNearby = new WorldLocation(3200, 3200, 0);
        OverlaySessionFixture travelFixture = new OverlaySessionFixture(task("scene-check")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Walk to gate")
                .worldPoint(target).build())).build());
        travelFixture.publishInitialSnapshot();
        AutopilotSession session = mock(AutopilotSession.class);
        when(session.getViewSnapshot()).thenReturn(new SessionViewSnapshot(
            SessionPhase.SYNCED,
            travelFixture.session.getLatestSnapshot(),
            AccountState.builder().playerLocation(playerNearby).build()));

        AtomicReference<WorldView> currentWorldView = new AtomicReference<>(fakeWorldView(3110, 3150, 0));
        Client client = fakeClient(currentWorldView);
        StepHudOverlay overlay = new StepHudOverlay(client, new IronmanAutopilotConfig() { }, session);
        overlay.setPreferredSize(new Dimension(280, 0));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNotNull(overlay.render(graphics.graphics()));
            assertTrue(renderedLines(graphics).contains("Travel to destination"));
            assertFalse(renderedLines(graphics).contains("Execute step"));
        }

        currentWorldView.set(fakeWorldView(3160, 3150, 0));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNotNull(overlay.render(graphics.graphics()));
            assertTrue(renderedLines(graphics).contains("Execute step"));
            assertFalse(renderedLines(graphics).contains("Travel to destination"));
        }
    }

    private static Client fakeClient(AtomicReference<WorldView> worldViewRef) {
        return (Client) Proxy.newProxyInstance(
            Client.class.getClassLoader(),
            new Class<?>[] {Client.class},
            (proxy, method, args) -> {
                if ("getTopLevelWorldView".equals(method.getName())) {
                    return worldViewRef.get();
                }
                return defaultValue(method.getReturnType());
            });
    }

    private static WorldView fakeWorldView(int baseX, int baseY, int plane) {
        return (WorldView) Proxy.newProxyInstance(
            WorldView.class.getClassLoader(),
            new Class<?>[] {WorldView.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getId":
                        return WorldView.TOPLEVEL;
                    case "getPlane":
                        return plane;
                    case "isTopLevel":
                        return true;
                    case "getBaseX":
                        return baseX;
                    case "getBaseY":
                        return baseY;
                    case "getSizeX":
                    case "getSizeY":
                        return Constants.SCENE_SIZE;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0.0f;
        }
        if (returnType == double.class) {
            return 0.0d;
        }
        return (byte) 0;
    }

    @Test
    void render_routeInstructionsChange_refreshesCachedPanel() {
        WorldLocation target = new WorldLocation(3200, 3200, 0);
        OverlaySessionFixture travel = new OverlaySessionFixture(task("travel")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Travel").worldPoint(target).build())).build());
        travel.publishInitialSnapshot();
        AutopilotSession session = mock(AutopilotSession.class);
        when(session.getViewSnapshot()).thenReturn(new SessionViewSnapshot(SessionPhase.SYNCED,
            travel.session.getLatestSnapshot(),
            AccountState.builder().playerLocation(new WorldLocation(3100, 3100, 0)).build()));
        AtomicReference<List<String>> instructions = new AtomicReference<>(List.of());
        StepHudOverlay overlay = new StepHudOverlay(null, new IronmanAutopilotConfig() {
            @Override
            public boolean showStepHudOverlay() {
                return true;
            }
        }, session, instructions::get);
        overlay.setPreferredSize(new Dimension(280, 0));
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
        }

        instructions.set(List.of("Boat", "Gate"));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());
            assertTrue(graphics.coloredText().contains(Map.entry(new java.awt.Color(125, 224, 255), "Route: Boat -> Gate")));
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
