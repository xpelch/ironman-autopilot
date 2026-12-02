package com.ironmanautopilot.overlay;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.state.AutopilotSession;

import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import java.awt.Dimension;
import java.awt.Graphics2D;

public final class StepHudOverlay extends OverlayPanel {
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private AutopilotSnapshot renderedSnapshot;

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

        if (!config.showStepHudOverlay() || snapshot == null) {
            return null;
        }

        if (snapshot != renderedSnapshot) {
            StepHudModel model =
                    StepHudModel.from(snapshot, session.getCurrentAccountState()).orElseThrow();
            renderModel(model);
            renderedSnapshot = snapshot;
        }

        return super.render(graphics);
    }

    private void renderModel(StepHudModel model) {
        panelComponent.getChildren().clear();
        panelComponent.getChildren().add(TitleComponent.builder().text(model.getHeader()).build());
        addLine(model.getTaskTitle());
        addLine(model.getStepText());
        model.getHintLine().ifPresent(this::addLine);
        model.getMissingItemLines().forEach(this::addLine);

        if (model.isShowBankSyncNotice()) {
            addLine("Open bank to sync");
        }
    }

    private void addLine(String text) {
        panelComponent.getChildren().add(LineComponent.builder().left(text).build());
    }
}
