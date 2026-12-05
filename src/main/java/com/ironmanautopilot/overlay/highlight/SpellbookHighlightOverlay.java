package com.ironmanautopilot.overlay.highlight;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.GuidancePhaseResolver;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TeleportSpell;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public final class SpellbookHighlightOverlay extends Overlay {
    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;

    @Inject
    public SpellbookHighlightOverlay(
        Client client,
        IronmanAutopilotConfig config,
        AutopilotSession session) {
        this.client = Objects.requireNonNull(client, "client");
        this.config = Objects.requireNonNull(config, "config");
        this.session = Objects.requireNonNull(session, "session");

        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(PRIORITY_HIGH);
    }

    public static Set<TeleportSpell> resolveEligibleSpells(
        SessionViewSnapshot snapshot,
        GuidancePhase phase,
        int activeSpellbookVarbit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(phase, "phase");

        if (phase != GuidancePhase.TRAVEL) {
            return Set.of();
        }

        AutopilotSnapshot autopilot = snapshot.getAutopilotSnapshot().orElse(null);

        if (autopilot == null) {
            return Set.of();
        }

        Set<TeleportSpell> stepSpells = autopilot.getActiveStep()
            .map(StepDefinition::getTeleportSpells)
            .orElseGet(Set::of);
        Set<TeleportSpell> taskSpells = autopilot.getActiveTask()
            .map(TaskDefinition::getTeleportSpells)
            .orElseGet(Set::of);

        if (stepSpells.isEmpty() && taskSpells.isEmpty()) {
            return Set.of();
        }

        int magicLevel = snapshot.getAccountState().getSkillLevel(Skill.MAGIC);
        Set<TeleportSpell> eligible = new LinkedHashSet<>();

        collectEligibleSpells(stepSpells, activeSpellbookVarbit, magicLevel, eligible);
        collectEligibleSpells(taskSpells, activeSpellbookVarbit, magicLevel, eligible);

        return eligible.isEmpty() ? Set.of() : Collections.unmodifiableSet(eligible);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showWidgetHighlights()) {
            return null;
        }

        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase phase = GuidancePhaseResolver.resolve(
            view,
            target -> GuidancePhaseResolver.isInLoadedScene(client, target));

        if (phase != GuidancePhase.TRAVEL) {
            return null;
        }

        int activeSpellbookVarbit = client.getVarbitValue(VarbitID.SPELLBOOK);
        Set<TeleportSpell> eligibleSpells = resolveEligibleSpells(view, phase, activeSpellbookVarbit);

        if (eligibleSpells.isEmpty()) {
            return null;
        }

        for (TeleportSpell spell : eligibleSpells) {
            renderSpellHighlight(graphics, spell);
        }

        return null;
    }

    private void renderSpellHighlight(Graphics2D graphics, TeleportSpell spell) {
        Widget spellWidget = client.getWidget(TeleportSpellWidgets.componentId(spell));

        if (spellWidget == null || spellWidget.isHidden()) {
            return;
        }

        Rectangle bounds = spellWidget.getBounds();

        if (WidgetHighlightRenderer.hasPositiveArea(bounds)) {
            WidgetHighlightRenderer.drawGlowBox(graphics, bounds, WidgetHighlightRenderer.TRAVEL_STYLE);
        }
    }

    private static void collectEligibleSpells(
        Set<TeleportSpell> candidates,
        int activeSpellbookVarbit,
        int magicLevel,
        Set<TeleportSpell> eligible) {
        for (TeleportSpell spell : candidates) {
            if (spell.getSpellbook().getVarbitValue() == activeSpellbookVarbit
                && magicLevel >= spell.getRequiredMagicLevel()) {
                eligible.add(spell);
            }
        }
    }
}
