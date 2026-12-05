package com.ironmanautopilot.overlay.highlight;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.overlay.LoadedSceneGuidance;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

public final class ActionItemHighlightOverlay extends WidgetItemOverlay {
    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private boolean frameActive;
    private GuidancePhase framePhase = GuidancePhase.INACTIVE;
    private Set<Integer> frameHighlightedItemIds = Set.of();

    @Inject
    public ActionItemHighlightOverlay(
        Client client,
        IronmanAutopilotConfig config,
        AutopilotSession session) {
        this.client = Objects.requireNonNull(client, "client");
        this.config = Objects.requireNonNull(config, "config");
        this.session = Objects.requireNonNull(session, "session");

        showOnInventory();
        showOnEquipment();
    }

    public static Set<Integer> resolveHighlightedItemIds(SessionViewSnapshot snapshot, GuidancePhase phase) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(phase, "phase");

        AutopilotSnapshot autopilot = snapshot.getAutopilotSnapshot().orElse(null);

        if (autopilot == null) {
            return Set.of();
        }

        switch (phase) {
            case INACTIVE:
            case YIELDED_TO_QUEST_HELPER:
            case PREP:
                return Set.of();
            case TRAVEL:
                return resolveTravelItemIds(autopilot);
            case EXECUTE:
                return resolveExecuteItemIds(autopilot);
            default:
                throw new IllegalArgumentException("Unsupported guidance phase: " + phase);
        }
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showWidgetHighlights()) {
            return null;
        }

        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase phase = LoadedSceneGuidance.resolvePhase(client, view);
        Set<Integer> highlightedItemIds = resolveHighlightedItemIds(view, phase);

        if (highlightedItemIds.isEmpty()) {
            return null;
        }

        frameActive = true;
        framePhase = phase;
        frameHighlightedItemIds = highlightedItemIds;
        try {
            return super.render(graphics);
        } finally {
            frameActive = false;
            framePhase = GuidancePhase.INACTIVE;
            frameHighlightedItemIds = Set.of();
        }
    }

    @Override
    public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem) {
        if (widgetItem == null) {
            return;
        }

        GuidancePhase phase;
        Set<Integer> highlightedItemIds;
        if (frameActive) {
            phase = framePhase;
            highlightedItemIds = frameHighlightedItemIds;
        } else {
            if (!config.showWidgetHighlights()) {
                return;
            }
            SessionViewSnapshot view = session.getViewSnapshot();
            phase = LoadedSceneGuidance.resolvePhase(client, view);
            highlightedItemIds = resolveHighlightedItemIds(view, phase);
        }

        if (!highlightedItemIds.contains(itemId)) {
            return;
        }

        Rectangle bounds = widgetItem.getCanvasBounds();

        if (!WidgetHighlightRenderer.hasPositiveArea(bounds)) {
            return;
        }

        WidgetHighlightRenderer.HighlightStyle style = phase == GuidancePhase.TRAVEL
            ? WidgetHighlightRenderer.TRAVEL_STYLE
            : WidgetHighlightRenderer.EXECUTE_STYLE;
        WidgetHighlightRenderer.drawGlowBox(graphics, bounds, style);
    }

    private static Set<Integer> resolveTravelItemIds(AutopilotSnapshot autopilot) {
        Set<Integer> stepItemIds = autopilot.getActiveStep()
            .map(StepDefinition::getTeleportItemIds)
            .orElseGet(Set::of);
        Set<Integer> taskItemIds = autopilot.getActiveTask()
            .map(TaskDefinition::getTeleportItemIds)
            .orElseGet(Set::of);

        if (stepItemIds.isEmpty() && taskItemIds.isEmpty()) {
            return Set.of();
        }

        Set<Integer> resolved = new LinkedHashSet<>(stepItemIds);
        resolved.addAll(taskItemIds);
        return Collections.unmodifiableSet(resolved);
    }

    private static Set<Integer> resolveExecuteItemIds(AutopilotSnapshot autopilot) {
        List<ItemRequirement> stepItems = autopilot.getActiveStep()
            .map(StepDefinition::getItems)
            .orElseGet(List::of);

        if (stepItems.isEmpty()) {
            return Set.of();
        }

        Set<Integer> resolved = new LinkedHashSet<>();

        for (ItemRequirement requirement : stepItems) {
            resolved.add(requirement.getItemId());
        }

        return Collections.unmodifiableSet(resolved);
    }
}
