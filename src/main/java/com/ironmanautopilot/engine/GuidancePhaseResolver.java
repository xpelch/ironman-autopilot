package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

public final class GuidancePhaseResolver {
    private static final int FALLBACK_SCENE_RADIUS = 48;

    private GuidancePhaseResolver() {
    }

    public static GuidancePhase resolve(SessionViewSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return resolve(snapshot, target -> snapshot.getAccountState().getPlayerLocation()
            .map(player -> player.isWithinRadius(target, FALLBACK_SCENE_RADIUS)).orElse(false));
    }

    public static GuidancePhase resolve(SessionViewSnapshot snapshot, Predicate<WorldLocation> loadedScenePredicate) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(loadedScenePredicate, "loadedScenePredicate");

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
}
