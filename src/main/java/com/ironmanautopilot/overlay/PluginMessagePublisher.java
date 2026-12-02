package com.ironmanautopilot.overlay;

import net.runelite.client.events.PluginMessage;

@FunctionalInterface
public interface PluginMessagePublisher {
    void publish(PluginMessage message);
}
