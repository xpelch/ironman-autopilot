package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.Optional;
import java.util.function.Predicate;
import net.runelite.api.Client;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;

public final class GuidancePhaseResolver {
    private static final int FALLBACK_SCENE_RADIUS = 48;

    private GuidancePhaseResolver() {
    }

    public static GuidancePhase resolve(SessionViewSnapshot snapshot) {
        return resolve(snapshot, target -> snapshot.getAccountState().getPlayerLocation()
            .map(player -> player.isWithinRadius(target, FALLBACK_SCENE_RADIUS)).orElse(false));
    }

    public static GuidancePhase resolve(SessionViewSnapshot snapshot, Predicate<WorldLocation> loadedScenePredicate) {
        if (!snapshot.isLoggedIn() || snapshot.isGuidancePaused() || snapshot.getAutopilotSnapshot().isEmpty()) {
            return GuidancePhase.INACTIVE;
        }

        AutopilotSnapshot autopilot = snapshot.getAutopilotSnapshot().orElseThrow();
        if (autopilot.getActiveStep().isEmpty()) {
            return GuidancePhase.INACTIVE;
        }
        if (autopilot.isGuidanceYieldedToQuestHelper()) {
            return GuidancePhase.YIELDED_TO_QUEST_HELPER;
        }
        if (autopilot.getActiveStep().orElseThrow().getType() == StepType.WITHDRAW_BANK
                || autopilot.getMissingItems().stream().anyMatch(item -> item.getBankQuantity() > 0)) {
            return GuidancePhase.PREP;
        }

        Optional<WorldLocation> target = autopilot.getNavigationTarget();
        if (target.isEmpty()) {
            return GuidancePhase.EXECUTE;
        }

        return snapshot.getAccountState().getPlayerLocation()
            .filter(player -> player.getPlane() == target.orElseThrow().getPlane())
            .filter(player -> loadedScenePredicate.test(target.orElseThrow()))
            .map(player -> GuidancePhase.EXECUTE)
            .orElse(GuidancePhase.TRAVEL);
    }

    public static boolean isInLoadedScene(Client client, WorldLocation target) {
        if (client == null || target == null) {
            return false;
        }

        WorldView worldView = client.getTopLevelWorldView();
        return worldView != null && worldView.getPlane() == target.getPlane()
            && LocalPoint.fromWorld(worldView, target.getWorldX(), target.getWorldY()) != null;
    }
}
