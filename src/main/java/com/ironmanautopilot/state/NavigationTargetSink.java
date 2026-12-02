package com.ironmanautopilot.state;

import com.ironmanautopilot.model.WorldLocation;
import java.util.Optional;

public interface NavigationTargetSink {
    void syncTarget(Optional<WorldLocation> target, boolean enabled);

    void clear();

    void onTargetConsumerUnavailable();

    void onTargetConsumerAvailable();
}
