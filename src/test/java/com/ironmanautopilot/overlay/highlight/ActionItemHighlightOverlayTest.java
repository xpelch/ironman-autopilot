package com.ironmanautopilot.overlay.highlight;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.SessionViewSnapshot;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.WidgetItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

final class ActionItemHighlightOverlayTest {
    private static final Rectangle SLOT_BOUNDS = new Rectangle(12, 24, 36, 32);
    private static final WorldLocation TARGET_LOCATION = new WorldLocation(3210, 3425, 0);
    private static final WorldLocation FAR_LOCATION = new WorldLocation(2500, 3100, 0);

    @Test
    void resolveHighlightedItemIds_travelPhase_returnsUnionOfStepAndTaskTeleportItems() {
        TaskDefinition activeTask = task("varrock-trip")
            .teleportItemIds(Set.of(ItemID.CHRONICLE))
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Head to Varrock")
                .worldPoint(TARGET_LOCATION)
                .teleportItemIds(Set.of(ItemID.POH_TABLET_VARROCKTELEPORT))
                .items(List.of(new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(activeTask);
        harness.startAndSync();
        SessionViewSnapshot view = harness.session.getViewSnapshot();

        Set<Integer> highlighted = ActionItemHighlightOverlay.resolveHighlightedItemIds(view, GuidancePhase.TRAVEL);

        assertEquals(Set.of(ItemID.POH_TABLET_VARROCKTELEPORT, ItemID.CHRONICLE), highlighted);
    }

    @Test
    void resolveHighlightedItemIds_executePhase_returnsOnlyActiveStepItems() {
        TaskDefinition activeTask = task("dig-clue")
            .teleportItemIds(Set.of(ItemID.CHRONICLE))
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Dig near fountain")
                .worldPoint(TARGET_LOCATION)
                .teleportItemIds(Set.of(ItemID.POH_TABLET_VARROCKTELEPORT))
                .items(List.of(
                    new ItemRequirement(ItemID.SPADE, 1, "Spade"),
                    new ItemRequirement(ItemID.COINS, 50, "Coins")))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(activeTask);
        harness.startAndSync();
        SessionViewSnapshot view = harness.session.getViewSnapshot();

        Set<Integer> highlighted = ActionItemHighlightOverlay.resolveHighlightedItemIds(view, GuidancePhase.EXECUTE);

        assertEquals(Set.of(ItemID.SPADE, ItemID.COINS), highlighted);
    }

    @ParameterizedTest
    @EnumSource(value = GuidancePhase.class, names = {"INACTIVE", "YIELDED_TO_QUEST_HELPER", "PREP"})
    void resolveHighlightedItemIds_suppressedPhases_returnsEmptySet(GuidancePhase phase) {
        TaskDefinition activeTask = task("suppressed")
            .teleportItemIds(Set.of(ItemID.CHRONICLE))
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Go somewhere")
                .worldPoint(TARGET_LOCATION)
                .teleportItemIds(Set.of(ItemID.POH_TABLET_VARROCKTELEPORT))
                .items(List.of(new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(activeTask);
        harness.startAndSync();
        SessionViewSnapshot view = harness.session.getViewSnapshot();

        Set<Integer> highlighted = ActionItemHighlightOverlay.resolveHighlightedItemIds(view, phase);

        assertTrue(highlighted.isEmpty());
    }

    @Test
    void renderItemOverlay_travelPhaseWithMatchingTeleportItem_drawsHighlight() {
        TaskDefinition activeTask = task("travel-render")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Teleport to Varrock")
                .worldPoint(TARGET_LOCATION)
                .teleportItemIds(Set.of(ItemID.POH_TABLET_VARROCKTELEPORT))
                .items(List.of(new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(activeTask)
            .playerLocation(FAR_LOCATION);
        harness.startAndSync();
        WorldView farScene = HighlightTestSupport.worldView(2460, 3060, 0);
        Client client = HighlightTestSupport.fakeClient(farScene, Map.of(), Map.of());
        ActionItemHighlightOverlay overlay = new ActionItemHighlightOverlay(
            client,
            HighlightTestSupport.config(true),
            harness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.renderItemOverlay(
                graphics.graphics(),
                ItemID.POH_TABLET_VARROCKTELEPORT,
                widgetItem(ItemID.POH_TABLET_VARROCKTELEPORT));

            assertFalse(graphics.fills().isEmpty());
            assertFalse(graphics.outlines().isEmpty());
        }

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.renderItemOverlay(graphics.graphics(), ItemID.SPADE, widgetItem(ItemID.SPADE));

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }
    }

    @Test
    void renderItemOverlay_executePhaseWithMatchingStepItem_drawsHighlight() {
        TaskDefinition activeTask = task("execute-render")
            .steps(List.of(StepDefinition.builder(StepType.INTERACT_OBJECT, "Use spade at site")
                .worldPoint(TARGET_LOCATION)
                .objectIds(List.of(1234))
                .teleportItemIds(Set.of(ItemID.POH_TABLET_VARROCKTELEPORT))
                .items(List.of(new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(activeTask)
            .playerLocation(TARGET_LOCATION);
        harness.startAndSync();
        WorldView loadedScene = HighlightTestSupport.worldView(3180, 3400, 0);
        Client client = HighlightTestSupport.fakeClient(loadedScene, Map.of(), Map.of());
        ActionItemHighlightOverlay overlay = new ActionItemHighlightOverlay(
            client,
            HighlightTestSupport.config(true),
            harness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.renderItemOverlay(graphics.graphics(), ItemID.SPADE, widgetItem(ItemID.SPADE));

            assertFalse(graphics.fills().isEmpty());
            assertFalse(graphics.outlines().isEmpty());
        }

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.renderItemOverlay(
                graphics.graphics(),
                ItemID.POH_TABLET_VARROCKTELEPORT,
                widgetItem(ItemID.POH_TABLET_VARROCKTELEPORT));

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }
    }

    @Test
    void renderItemOverlay_configDisabledOrYieldedOrPausedOrPrep_drawsNothing() {
        TaskDefinition questTask = task("quest-yield")
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Finish quest")
                .quest(Quest.COOKS_ASSISTANT)
                .worldPoint(TARGET_LOCATION)
                .teleportItemIds(Set.of(ItemID.POH_TABLET_LUMBRIDGETELEPORT))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness yieldedHarness = new HighlightTestSupport.SessionHarness(questTask)
            .questState(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS)
            .playerLocation(FAR_LOCATION);
        yieldedHarness.startAndSync();
        Client client = HighlightTestSupport.fakeClient(
            HighlightTestSupport.worldView(2460, 3060, 0),
            Map.of(),
            Map.of());
        ActionItemHighlightOverlay yieldedOverlay = new ActionItemHighlightOverlay(
            client,
            HighlightTestSupport.config(true),
            yieldedHarness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(yieldedOverlay.render(graphics.graphics()));
            yieldedOverlay.renderItemOverlay(
                graphics.graphics(),
                ItemID.POH_TABLET_LUMBRIDGETELEPORT,
                widgetItem(ItemID.POH_TABLET_LUMBRIDGETELEPORT));

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        TaskDefinition travelTask = task("toggle-off")
            .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 100, "Coins")))
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Head to Varrock")
                .worldPoint(TARGET_LOCATION)
                .teleportItemIds(Set.of(ItemID.POH_TABLET_VARROCKTELEPORT))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness activeHarness = new HighlightTestSupport.SessionHarness(travelTask)
            .playerLocation(FAR_LOCATION);
        activeHarness.startAndSync();
        ActionItemHighlightOverlay disabledOverlay = new ActionItemHighlightOverlay(
            client,
            HighlightTestSupport.config(false),
            activeHarness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(disabledOverlay.render(graphics.graphics()));
            disabledOverlay.renderItemOverlay(
                graphics.graphics(),
                ItemID.POH_TABLET_VARROCKTELEPORT,
                widgetItem(ItemID.POH_TABLET_VARROCKTELEPORT));

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        activeHarness.session.setGuidancePaused(true);
        ActionItemHighlightOverlay pausedOverlay = new ActionItemHighlightOverlay(
            client,
            HighlightTestSupport.config(true),
            activeHarness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(pausedOverlay.render(graphics.graphics()));
            pausedOverlay.renderItemOverlay(
                graphics.graphics(),
                ItemID.POH_TABLET_VARROCKTELEPORT,
                widgetItem(ItemID.POH_TABLET_VARROCKTELEPORT));

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        activeHarness.session.setGuidancePaused(false);
        activeHarness.syncBank(Map.of(ItemID.COINS, 500));
        activeHarness.session.onGameTick();
        ActionItemHighlightOverlay prepOverlay = new ActionItemHighlightOverlay(
            client,
            HighlightTestSupport.config(true),
            activeHarness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(prepOverlay.render(graphics.graphics()));
            prepOverlay.renderItemOverlay(
                graphics.graphics(),
                ItemID.POH_TABLET_VARROCKTELEPORT,
                widgetItem(ItemID.POH_TABLET_VARROCKTELEPORT));

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }
    }

    private static WidgetItem widgetItem(int itemId) {
        return new WidgetItem(itemId, 1, new Rectangle(SLOT_BOUNDS), null, null);
    }
}
