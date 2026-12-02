package com.ironmanautopilot.engine;

import com.ironmanautopilot.state.AccountState;
import java.util.Objects;
import java.util.Optional;
import lombok.Getter;

@Getter
public final class AutopilotRequest {
    private final String routeId;
    private final AccountState accountState;
    private final Optional<String> focusedTaskId;
    private final Optional<TaskStepCursor> stepCursor;

    private AutopilotRequest(Builder builder) {
        routeId = builder.routeId;
        accountState = builder.accountState;
        focusedTaskId = builder.focusedTaskId;
        stepCursor = builder.stepCursor;
    }

    public static Builder builder(String routeId, AccountState accountState) {
        return new Builder(routeId, accountState);
    }

    public static final class Builder {
        private final String routeId;
        private final AccountState accountState;
        private Optional<String> focusedTaskId = Optional.empty();
        private Optional<TaskStepCursor> stepCursor = Optional.empty();

        private Builder(String routeId, AccountState accountState) {
            this.routeId = Objects.requireNonNull(routeId, "routeId");
            this.accountState = Objects.requireNonNull(accountState, "accountState");
        }

        public Builder focusedTaskId(String focusedTaskId) {
            this.focusedTaskId = Optional.of(focusedTaskId);
            return this;
        }

        /** An empty cursor starts scanning the active task from its first step. */
        public Builder stepCursor(Optional<TaskStepCursor> stepCursor) {
            this.stepCursor = Objects.requireNonNull(stepCursor, "stepCursor");
            return this;
        }

        public AutopilotRequest build() {
            return new AutopilotRequest(this);
        }
    }
}
