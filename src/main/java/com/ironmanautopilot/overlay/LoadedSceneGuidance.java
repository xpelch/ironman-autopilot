package com.ironmanautopilot.overlay;

import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.GuidancePhaseResolver;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

public final class LoadedSceneGuidance {
    private LoadedSceneGuidance() {
    }

    public static boolean isInLoadedScene(Client client, WorldLocation target) {
        if (client == null || target == null) {
            return false;
        }

        WorldView worldView = client.getTopLevelWorldView();
        return worldView != null
            && worldView.getPlane() == target.getPlane()
            && LocalPoint.fromWorld(worldView, target.getWorldX(), target.getWorldY()) != null;
    }

    public static boolean isInLoadedScene(WorldView worldView, WorldPoint point) {
        return worldView != null
            && point != null
            && point.getPlane() == worldView.getPlane()
            && LocalPoint.fromWorld(worldView, point.getX(), point.getY()) != null;
    }

    public static GuidancePhase resolvePhase(Client client, SessionViewSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return GuidancePhaseResolver.resolve(snapshot, target -> isInLoadedScene(client, target));
    }
}
