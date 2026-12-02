package com.ironmanautopilot.state;

import com.ironmanautopilot.model.WorldLocation;

public interface NavigationTargetSink {
    void publishTarget(WorldLocation target);

    void clear();

    void onTargetConsumerUnavailable();

    void onTargetConsumerAvailable();
}
