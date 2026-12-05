package com.ironmanautopilot.overlay.highlight;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TeleportSpell;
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
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

final class SpellbookHighlightOverlayTest {
    private static final WorldLocation VARROCK_LOCATION = new WorldLocation(3210, 3425, 0);
    private static final WorldLocation FAR_LOCATION = new WorldLocation(2500, 3100, 0);
    private static final Rectangle SPELL_BOUNDS = new Rectangle(560, 260, 24, 24);

    @Test
    void resolveEligibleSpells_travelPhase_filtersByActiveSpellbookAndMagicLevel() {
        TaskDefinition travelTask = task("multi-book")
            .teleportSpells(Set.of(TeleportSpell.CAMELOT_TELEPORT, TeleportSpell.KHARYRLL_TELEPORT))
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Travel to destination")
                .worldPoint(VARROCK_LOCATION)
                .teleportSpells(Set.of(TeleportSpell.HOME_TELEPORT, TeleportSpell.VARROCK_TELEPORT))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(travelTask)
            .skillLevel(Skill.MAGIC, 30);
        harness.startAndSync();
        SessionViewSnapshot view = harness.session.getViewSnapshot();

        Set<TeleportSpell> standardSpells = SpellbookHighlightOverlay.resolveEligibleSpells(
            view,
            GuidancePhase.TRAVEL,
            TeleportSpell.Spellbook.STANDARD.getVarbitValue());
        Set<TeleportSpell> ancientSpells = SpellbookHighlightOverlay.resolveEligibleSpells(
            view,
            GuidancePhase.TRAVEL,
            TeleportSpell.Spellbook.ANCIENT.getVarbitValue());

        assertEquals(Set.of(TeleportSpell.HOME_TELEPORT, TeleportSpell.VARROCK_TELEPORT), standardSpells);
        assertTrue(ancientSpells.isEmpty());
    }

    @Test
    void resolveEligibleSpells_highMagicOnAncientSpellbook_returnsAncientSpell() {
        TaskDefinition ancientTask = task("canifis-trip")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Teleport to Canifis")
                .worldPoint(new WorldLocation(3495, 3488, 0))
                .teleportSpells(Set.of(TeleportSpell.KHARYRLL_TELEPORT, TeleportSpell.VARROCK_TELEPORT))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(ancientTask)
            .skillLevel(Skill.MAGIC, 66);
        harness.startAndSync();

        Set<TeleportSpell> eligible = SpellbookHighlightOverlay.resolveEligibleSpells(
            harness.session.getViewSnapshot(),
            GuidancePhase.TRAVEL,
            TeleportSpell.Spellbook.ANCIENT.getVarbitValue());

        assertEquals(Set.of(TeleportSpell.KHARYRLL_TELEPORT), eligible);
    }

    @ParameterizedTest
    @EnumSource(value = GuidancePhase.class, names = {"INACTIVE", "YIELDED_TO_QUEST_HELPER", "PREP", "EXECUTE"})
    void resolveEligibleSpells_nonTravelPhases_returnsEmptySet(GuidancePhase phase) {
        TaskDefinition travelTask = task("non-travel")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Travel to Lumbridge")
                .worldPoint(VARROCK_LOCATION)
                .teleportSpells(Set.of(TeleportSpell.HOME_TELEPORT))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(travelTask)
            .skillLevel(Skill.MAGIC, 99);
        harness.startAndSync();

        Set<TeleportSpell> eligible = SpellbookHighlightOverlay.resolveEligibleSpells(
            harness.session.getViewSnapshot(),
            phase,
            TeleportSpell.Spellbook.STANDARD.getVarbitValue());

        assertTrue(eligible.isEmpty());
    }

    @Test
    void render_visibleEligibleSpellInTravelPhase_drawsHighlight() {
        TaskDefinition travelTask = task("varrock-spell")
            .steps(List.of(StepDefinition.builder(StepType.GO_TO, "Teleport to Varrock")
                .worldPoint(VARROCK_LOCATION)
                .teleportSpells(Set.of(TeleportSpell.VARROCK_TELEPORT))
                .build()))
            .build();
        HighlightTestSupport.SessionHarness harness = new HighlightTestSupport.SessionHarness(travelTask)
            .skillLevel(Skill.MAGIC, 25)
            .playerLocation(FAR_LOCATION);
        harness.startAndSync();

        int varrockComponentId = TeleportSpellWidgets.componentId(TeleportSpell.VARROCK_TELEPORT);
        Widget visibleSpell = HighlightTestSupport.spellWidget(SPELL_BOUNDS, false);
        WorldView farScene = HighlightTestSupport.worldView(2460, 3060, 0);
        Client client = HighlightTestSupport.fakeClient(
            farScene,
            Map.of(VarbitID.SPELLBOOK, TeleportSpell.Spellbook.STANDARD.getVarbitValue()),
            Map.of(varrockComponentId, visibleSpell));
        SpellbookHighlightOverlay overlay = new SpellbookHighlightOverlay(
            client,
            HighlightTestSupport.config(true),
            harness.session);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.render(graphics.graphics());

            assertEquals(1, graphics.fills().size());
            assertFalse(graphics.outlines().isEmpty());
        }
    }

    @Test
    void render_hiddenWidgetOrDisabledConfigOrPausedOrYielded_drawsNothing() {
        TaskDefinition questTask = task("quest-spell")
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Quest step")
                .quest(Quest.COOKS_ASSISTANT)
                .worldPoint(VARROCK_LOCATION)
                .teleportSpells(Set.of(TeleportSpell.HOME_TELEPORT))
                .build()))
            .build();
        int homeComponentId = TeleportSpellWidgets.componentId(TeleportSpell.HOME_TELEPORT);
        WorldView farScene = HighlightTestSupport.worldView(2460, 3060, 0);

        HighlightTestSupport.SessionHarness hiddenHarness = new HighlightTestSupport.SessionHarness(questTask)
            .playerLocation(FAR_LOCATION);
        hiddenHarness.startAndSync();
        Client hiddenClient = HighlightTestSupport.fakeClient(
            farScene,
            Map.of(VarbitID.SPELLBOOK, TeleportSpell.Spellbook.STANDARD.getVarbitValue()),
            Map.of(homeComponentId, HighlightTestSupport.spellWidget(SPELL_BOUNDS, true)));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new SpellbookHighlightOverlay(hiddenClient, HighlightTestSupport.config(true), hiddenHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
        }

        Client visibleClient = HighlightTestSupport.fakeClient(
            farScene,
            Map.of(VarbitID.SPELLBOOK, TeleportSpell.Spellbook.STANDARD.getVarbitValue()),
            Map.of(homeComponentId, HighlightTestSupport.spellWidget(SPELL_BOUNDS, false)));

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new SpellbookHighlightOverlay(visibleClient, HighlightTestSupport.config(false), hiddenHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
        }

        hiddenHarness.session.setGuidancePaused(true);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new SpellbookHighlightOverlay(visibleClient, HighlightTestSupport.config(true), hiddenHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
        }

        HighlightTestSupport.SessionHarness yieldedHarness = new HighlightTestSupport.SessionHarness(questTask)
            .questState(Quest.COOKS_ASSISTANT, QuestState.IN_PROGRESS)
            .playerLocation(FAR_LOCATION);
        yieldedHarness.startAndSync();

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            new SpellbookHighlightOverlay(visibleClient, HighlightTestSupport.config(true), yieldedHarness.session)
                .render(graphics.graphics());

            assertTrue(graphics.fills().isEmpty());
        }
    }
}
