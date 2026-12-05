package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.ui.theme.OsrsTheme.*;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.AutopilotSession;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.Optional;

public final class StepHudOverlay extends OverlayPanel {
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private AutopilotSnapshot renderedSnapshot;
    private Optional<WorldLocation> renderedLocation = Optional.empty();

    @Inject
    public StepHudOverlay(IronmanAutopilotConfig config, AutopilotSession session) {
        this.config = config;
        this.session = session;

        setPosition(OverlayPosition.TOP_LEFT);
        setPriority(PRIORITY_MED);
        setClearChildren(false);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        AutopilotSnapshot snapshot = session.getLatestSnapshot().orElse(null);

        if (session.isGuidancePaused() || !config.showStepHudOverlay() || snapshot == null) {
            return null;
        }

        AccountState accountState = session.getCurrentAccountState();
        Optional<WorldLocation> location = accountState.getPlayerLocation();
        if (snapshot != renderedSnapshot || !location.equals(renderedLocation)) {
            StepHudModel model = StepHudModel.from(snapshot, accountState);
            renderModel(model);
            renderedSnapshot = snapshot;
            renderedLocation = location;
        }

        return super.render(graphics);
    }

    private void renderModel(StepHudModel model) {
        panelComponent.getChildren().clear();
        panelComponent.getChildren().add(TitleComponent.builder().text(model.getHeader()).color(OSRS_ORANGE).build());
        addLine(model.getTaskTitle(), OSRS_ORANGE);
        addLine(model.getStepText(), OSRS_YELLOW);
        switch (model.getGuidancePhase()) {
            case PREP:
                addLine("Prep: withdraw items from bank", OSRS_AMBER);
                break;
            case TRAVEL:
                addLine("Travel to destination", OSRS_QUEST_BLUE);
                break;
            case EXECUTE:
                addLine("Execute step", OSRS_GREEN);
                break;
            case YIELDED_TO_QUEST_HELPER:
                addLine("Quest Helper active", OSRS_MUTED);
                break;
            case INACTIVE:
                break;
            default:
                throw new IllegalArgumentException("Unsupported guidance phase: " + model.getGuidancePhase());
        }
        model.getLocationHint().ifPresent(text -> addLine(text, OSRS_QUEST_BLUE));
        model.getFirstTip().ifPresent(text -> addLine(text, OSRS_TEXT));
        model.getDistanceReadout().ifPresent(readout -> addLine(readout.getText(), distanceColor(readout.getStatus())));
        model.getHintLine().ifPresent(text -> addLine(text, OSRS_TEXT));
        model.getMissingItemLines().forEach(text -> addLine(text, OSRS_RED));

        if (model.isShowBankSyncNotice()) {
            addLine("Open bank to sync", OSRS_AMBER);
        }
    }

    private static Color distanceColor(StepHudModel.DistanceStatus status) {
        switch (status) {
            case DIFFERENT_PLANE:
                return OSRS_AMBER;
            case ARRIVED:
                return OSRS_GREEN;
            case AWAY:
                return OSRS_MUTED;
            default:
                throw new IllegalArgumentException("Unsupported distance status: " + status);
        }
    }

    private void addLine(String text, Color color) {
        panelComponent.getChildren().add(LineComponent.builder().left(text).leftColor(color).build());
    }
}
