package com.ironmanautopilot.state;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import java.util.Optional;
import lombok.NonNull;
import lombok.Value;

@Value
public class SessionViewSnapshot {
    boolean loggedIn;
    @NonNull Optional<AutopilotSnapshot> autopilotSnapshot;
    @NonNull AccountState accountState;
}
