package com.ironmanautopilot.overlay.highlight;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.widgets.Widget;
import org.junit.jupiter.api.Test;

final class DialogChoiceHighlightOverlayTest {
    private static final WorldLocation TARGET_LOCATION = new WorldLocation(3208, 3216, 0);
    private static final Rectangle FIRST_OPTION_BOUNDS = new Rectangle(40, 380, 260, 18);
    private static final Rectangle SECOND_OPTION_BOUNDS = new Rectangle(40, 400, 260, 18);

    @Test
    void stripFormattingTags_textWithOsrsTags_removesAllTags() {
        String formatted = "<col=ff0000>Yes,</col> <shad=0>I'm looking</shad> for a <img=1>quest!";

        String stripped = DialogChoiceHighlightOverlay.stripFormattingTags(formatted);

        assertEquals("Yes, I'm looking for a quest!", stripped);
        assertEquals("", DialogChoiceHighlightOverlay.stripFormattingTags(null));
        assertEquals("", DialogChoiceHighlightOverlay.stripFormattingTags(""));
    }

    @Test
    void matchesAnyHint_caseInsensitiveAndTagStripped_matchesExpectedOptionsOnly() {
        List<String> hints = List.of("   ", "looking for a quest", "claim reward");

        assertTrue(DialogChoiceHighlightOverlay.matchesAnyHint(
            "<col=000080>I'm LOOKING FOR A QUEST.</col>",
            hints));
        assertTrue(DialogChoiceHighlightOverlay.matchesAnyHint("Claim reward please", hints));
        assertFalse(DialogChoiceHighlightOverlay.matchesAnyHint("Never mind.", hints));
        assertFalse(DialogChoiceHighlightOverlay.matchesAnyHint("Anything", List.of("  ")));
        assertFalse(DialogChoiceHighlightOverlay.matchesAnyHint(null, hints));
    }

    @Test
    void render_matchingVisibleDialogOption_drawsGlowBoxAndLeftChevron() {
        TaskDefinition dialogTask = task("talk-npc")
            .steps(List.of(StepDefinition.builder(StepType.TALK_TO_NPC, "Claim cloak from Two-pints")
                .worldPoint(TARGET_LOCATION)
                .npcIds(List.of(NpcID.ARDY_TWOPINTS_DIARY))
                .dialogHints(List.of("easy diary reward"))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(dialogTask)
            .playerLocation(TARGET_LOCATION);
        harness.startAndSync();

        Widget titleWidget = HighlightTestSupport.dialogOption("Select an Option", new Rectangle(40, 360, 260, 18), false);
        Widget matchingOption = HighlightTestSupport.dialogOption(
            "<col=000080>Ask about the Easy Diary reward.</col>",
            FIRST_OPTION_BOUNDS,
            false);
        Widget unrelatedOption = HighlightTestSupport.dialogOption("Goodbye.", SECOND_OPTION_BOUNDS, false);
        Widget optionsContainer = HighlightTestSupport.dialogContainer(false, titleWidget, matchingOption, unrelatedOption);

        WorldView loadedScene = HighlightTestSupport.worldView(3180, 3190, 0);
        Client client = HighlightTestSupport.fakeClient(
            loadedScene,
            Map.of(),
            Map.of(InterfaceID.Chatmenu.OPTIONS, optionsContainer));
        DialogChoiceHighlightOverlay overlay = new DialogChoiceHighlightOverlay(
            client,
            HighlightTestSupport.config(true),
            harness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertEquals(2, graphics.fills().size());
            assertTrue(graphics.fills().stream().anyMatch(Polygon.class::isInstance));
            assertEquals(2, graphics.outlines().size());
        }
    }

    @Test
    void render_titleBannerMatchesHint_skipsChildZeroAndHighlightsSelectableChoiceOnly() {
        TaskDefinition dialogTask = task("title-banner-check")
            .steps(List.of(StepDefinition.builder(StepType.TALK_TO_NPC, "Select teleport destination")
                .worldPoint(TARGET_LOCATION)
                .npcIds(List.of(NpcID.ARDY_TWOPINTS_DIARY))
                .dialogHints(List.of("option"))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(dialogTask)
            .playerLocation(TARGET_LOCATION);
        harness.startAndSync();

        Widget matchingTitleBanner = HighlightTestSupport.dialogOption(
            "Select an Option", new Rectangle(40, 360, 260, 18), false);
        Widget nonMatchingChoice = HighlightTestSupport.dialogOption("Goodbye.", FIRST_OPTION_BOUNDS, false);
        WorldView loadedScene = HighlightTestSupport.worldView(3180, 3190, 0);
        Client titleOnlyClient = HighlightTestSupport.fakeClient(
            loadedScene,
            Map.of(),
            Map.of(
                InterfaceID.Chatmenu.OPTIONS,
                HighlightTestSupport.dialogContainer(false, matchingTitleBanner, nonMatchingChoice)));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new DialogChoiceHighlightOverlay(titleOnlyClient, HighlightTestSupport.config(true), harness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        Widget matchingChoice = HighlightTestSupport.dialogOption(
            "First option", FIRST_OPTION_BOUNDS, false);
        Client choiceClient = HighlightTestSupport.fakeClient(
            loadedScene,
            Map.of(),
            Map.of(
                InterfaceID.Chatmenu.OPTIONS,
                HighlightTestSupport.dialogContainer(false, matchingTitleBanner, matchingChoice)));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new DialogChoiceHighlightOverlay(choiceClient, HighlightTestSupport.config(true), harness.session)
                .render(graphics.graphics());

            assertEquals(2, graphics.fills().size());
            assertEquals(2, graphics.outlines().size());
        }
    }

    @Test
    void render_nonMatchingOrHiddenOrSuppressed_drawsNothing() {
        TaskDefinition questTask = task("dialog-suppressed")
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Start quest")
                .quest(Quest.COOKS_ASSISTANT)
                .worldPoint(TARGET_LOCATION)
                .dialogHints(List.of("what's wrong"))
                .build()))
            .build();
        Widget titleBanner = HighlightTestSupport.dialogOption("Select an Option", new Rectangle(40, 360, 260, 18), false);
        Widget matchingOption = HighlightTestSupport.dialogOption("What's wrong?", FIRST_OPTION_BOUNDS, false);
        Widget optionsContainer = HighlightTestSupport.dialogContainer(false, titleBanner, matchingOption);
        WorldView loadedScene = HighlightTestSupport.worldView(3180, 3190, 0);
        Client client = HighlightTestSupport.fakeClient(
            loadedScene,
            Map.of(),
            Map.of(InterfaceID.Chatmenu.OPTIONS, optionsContainer));

        HighlightTestSupport.SessionHarness activeHarness = new HighlightTestSupport.SessionHarness(questTask)
            .playerLocation(TARGET_LOCATION);
        activeHarness.startAndSync();

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new DialogChoiceHighlightOverlay(client, HighlightTestSupport.config(false), activeHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        activeHarness.session.setGuidancePaused(true);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new DialogChoiceHighlightOverlay(client, HighlightTestSupport.config(true), activeHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        HighlightTestSupport.SessionHarness yieldedHarness = new HighlightTestSupport.SessionHarness(questTask)
            .questState(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS)
            .playerLocation(TARGET_LOCATION);
        yieldedHarness.startAndSync();

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new DialogChoiceHighlightOverlay(client, HighlightTestSupport.config(true), yieldedHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        Widget hiddenOption = HighlightTestSupport.dialogOption("What's wrong?", FIRST_OPTION_BOUNDS, true);
        Client hiddenClient = HighlightTestSupport.fakeClient(
            loadedScene,
            Map.of(),
            Map.of(InterfaceID.Chatmenu.OPTIONS, HighlightTestSupport.dialogContainer(false, titleBanner, hiddenOption)));
        activeHarness.session.setGuidancePaused(false);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new DialogChoiceHighlightOverlay(hiddenClient, HighlightTestSupport.config(true), activeHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }

        Widget nonMatchingOption = HighlightTestSupport.dialogOption("Just passing through.", FIRST_OPTION_BOUNDS, false);
        Client nonMatchingClient = HighlightTestSupport.fakeClient(
            loadedScene,
            Map.of(),
            Map.of(InterfaceID.Chatmenu.OPTIONS, HighlightTestSupport.dialogContainer(false, titleBanner, nonMatchingOption)));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new DialogChoiceHighlightOverlay(nonMatchingClient, HighlightTestSupport.config(true), activeHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.outlines().isEmpty());
        }
    }
}
