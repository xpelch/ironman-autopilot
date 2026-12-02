package com.ironmanautopilot;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public final class IronmanAutopilotPluginTest {
    private IronmanAutopilotPluginTest() {
    }

    public static void main(String[] args) throws Exception {
        ExternalPluginManager.loadBuiltin(IronmanAutopilotPlugin.class);
        RuneLite.main(args);
    }
}
