package com.ironmanautopilot.state;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.model.RouteDefinition;
import java.util.Optional;
import lombok.NonNull;
import lombok.Value;

@Value
public class SessionViewSnapshot {
    boolean loggedIn;
    boolean accountSynced;
    @NonNull Optional<AutopilotSnapshot> autopilotSnapshot;
    @NonNull AccountState accountState;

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
