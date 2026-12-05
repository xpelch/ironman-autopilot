package com.ironmanautopilot.state;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.GuidancePhaseResolver;
import com.ironmanautopilot.model.WorldLocation;
import java.util.function.Predicate;
import com.ironmanautopilot.model.RouteDefinition;
import java.util.Objects;
import java.util.Optional;
import lombok.Value;

@Value
public class SessionViewSnapshot {
    SessionPhase phase;
    Optional<AutopilotSnapshot> autopilotSnapshot;
    AccountState accountState;
    boolean guidancePaused;

    public SessionViewSnapshot(
        SessionPhase phase, Optional<AutopilotSnapshot> autopilotSnapshot, AccountState accountState) {
        this.phase = Objects.requireNonNull(phase, "phase");
        this.autopilotSnapshot = Objects.requireNonNull(autopilotSnapshot, "autopilotSnapshot");
        this.accountState = Objects.requireNonNull(accountState, "accountState");
        this.guidancePaused = false;
        if (phase == SessionPhase.OFFLINE && autopilotSnapshot.isPresent()) {
            throw new IllegalArgumentException("An offline session cannot have an autopilot snapshot");
        }
    }

    private SessionViewSnapshot(SessionViewSnapshot source, boolean guidancePaused) {
        this.phase = source.phase;
        this.autopilotSnapshot = source.autopilotSnapshot;
        this.accountState = source.accountState;
        this.guidancePaused = guidancePaused;
    }

    public SessionViewSnapshot withGuidancePaused(boolean paused) {
        return paused == guidancePaused ? this : new SessionViewSnapshot(this, paused);
    }

    public boolean isLoggedIn() {
        return phase != SessionPhase.OFFLINE;
    }

    public GuidancePhase resolveGuidancePhase() {
        return GuidancePhaseResolver.resolve(this);
    }

    public GuidancePhase resolveGuidancePhase(Predicate<WorldLocation> loadedScenePredicate) {
        return GuidancePhaseResolver.resolve(this, loadedScenePredicate);
    }

    public boolean isAccountSynced() {
        return phase == SessionPhase.SYNCED;
    }

    public boolean isBankSynced() {
        return accountState.hasBankSnapshot();
    }

    public Optional<String> getActiveRouteId() {
        return autopilotSnapshot.map(AutopilotSnapshot::getRoute).map(RouteDefinition::getId);
    }

    public boolean isUsingFocusedTask() {
        return autopilotSnapshot.map(AutopilotSnapshot::isUsingFocusedTask).orElse(false);
    }
}
