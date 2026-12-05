package com.ironmanautopilot.overlay.highlight;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.overlay.LoadedSceneGuidance;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public final class DialogChoiceHighlightOverlay extends Overlay {
    private static final Pattern FORMATTING_TAG_PATTERN = Pattern.compile("<[^>]*>");

    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;

    @Inject
    public DialogChoiceHighlightOverlay(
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

    public static String stripFormattingTags(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }

        return FORMATTING_TAG_PATTERN.matcher(text).replaceAll("");
    }

    public static boolean matchesAnyHint(String optionText, List<String> hints) {
        if (optionText == null || hints == null || hints.isEmpty()) {
            return false;
        }

        String normalizedOption = stripFormattingTags(optionText).trim().toLowerCase(Locale.ROOT);

        if (normalizedOption.isEmpty()) {
            return false;
        }

        for (String hint : hints) {
            if (hint == null || hint.isBlank()) {
                continue;
            }

            String normalizedHint = stripFormattingTags(hint).trim().toLowerCase(Locale.ROOT);

            if (!normalizedHint.isEmpty() && normalizedOption.contains(normalizedHint)) {
                return true;
            }
        }

        return false;
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showWidgetHighlights()) {
            return null;
        }

        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase phase = LoadedSceneGuidance.resolvePhase(client, view);

        if (phase == GuidancePhase.INACTIVE || phase == GuidancePhase.YIELDED_TO_QUEST_HELPER) {
            return null;
        }

        List<String> dialogHints = view.getAutopilotSnapshot()
            .flatMap(AutopilotSnapshot::getActiveStep)
            .map(StepDefinition::getDialogHints)
            .orElseGet(List::of);

        if (dialogHints.isEmpty()) {
            return null;
        }

        Widget optionsContainer = client.getWidget(InterfaceID.Chatmenu.OPTIONS);

        if (optionsContainer == null || optionsContainer.isHidden()) {
            return null;
        }

        Widget[] optionWidgets = optionsContainer.getDynamicChildren();

        if (optionWidgets == null) {
            return null;
        }

        // Dynamic child 0 is the non-selectable chatmenu title banner; selectable choices start at index 1.
        for (int index = 1; index < optionWidgets.length; index++) {
            renderMatchingOption(graphics, optionWidgets[index], dialogHints);
        }

        return null;
    }

    private static void renderMatchingOption(Graphics2D graphics, Widget optionWidget, List<String> dialogHints) {
        if (optionWidget == null || optionWidget.isHidden()) {
            return;
        }

        if (!matchesAnyHint(optionWidget.getText(), dialogHints)) {
            return;
        }

        Rectangle bounds = optionWidget.getBounds();

        if (!WidgetHighlightRenderer.hasPositiveArea(bounds)) {
            return;
        }

        WidgetHighlightRenderer.drawGlowBox(graphics, bounds, WidgetHighlightRenderer.DIALOG_STYLE);
        WidgetHighlightRenderer.drawLeftChevron(graphics, bounds, WidgetHighlightRenderer.DIALOG_STYLE.borderColor);
    }
}
