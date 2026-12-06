package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.ui.theme.OsrsTheme.*;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.GuidancePhaseResolver;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;

import net.runelite.api.Client;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public final class StepHudOverlay extends OverlayPanel {
    private static final Color ROUTE_COLOR = new Color(125, 224, 255);
    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private AutopilotSnapshot renderedSnapshot;
    private Optional<WorldLocation> renderedLocation = Optional.empty();
    private GuidancePhase renderedPhase;
    private final Supplier<List<String>> routeInstructionsSupplier;
    private List<String> renderedRouteInstructions = List.of();

    public StepHudOverlay(IronmanAutopilotConfig config, AutopilotSession session) {
        this(null, config, session);
    }

    @Inject
    public StepHudOverlay(Client client, IronmanAutopilotConfig config, AutopilotSession session) {
        this(client, config, session, List::of);
    }

    public StepHudOverlay(Client client, IronmanAutopilotConfig config, AutopilotSession session,
            Supplier<List<String>> routeInstructionsSupplier) {
        this.client = client;
        this.routeInstructionsSupplier = Objects.requireNonNull(routeInstructionsSupplier, "routeInstructionsSupplier");
        this.config = Objects.requireNonNull(config, "config");
        this.session = Objects.requireNonNull(session, "session");

        setPosition(OverlayPosition.TOP_LEFT);
        setPriority(PRIORITY_MED);
        setClearChildren(false);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!config.showStepHudOverlay()) {
            return null;
        }

        SessionViewSnapshot view = session.getViewSnapshot();
        GuidancePhase guidancePhase = client != null
            ? LoadedSceneGuidance.resolvePhase(client, view)
            : GuidancePhaseResolver.resolve(view);
        if (guidancePhase == GuidancePhase.INACTIVE || guidancePhase == GuidancePhase.YIELDED_TO_QUEST_HELPER) {
            return null;
        }

        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);
        if (snapshot == null) {
            return null;
        }

        AccountState accountState = view.getAccountState();
        Optional<WorldLocation> location = accountState.getPlayerLocation();
        List<String> routeInstructions = routeInstructionsSupplier.get();
        if (snapshot != renderedSnapshot || !location.equals(renderedLocation) || guidancePhase != renderedPhase
                || !routeInstructions.equals(renderedRouteInstructions)) {
            StepHudModel model = StepHudModel.from(snapshot, accountState, guidancePhase, routeInstructions);
            renderModel(model);
            renderedSnapshot = snapshot;
            renderedLocation = location;
            renderedPhase = guidancePhase;
            renderedRouteInstructions = List.copyOf(routeInstructions);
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
        model.getRouteSummaryLine().ifPresent(text -> addLine(text, ROUTE_COLOR));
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
