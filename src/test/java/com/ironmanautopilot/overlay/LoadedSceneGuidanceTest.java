package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import org.junit.jupiter.api.Test;

final class LoadedSceneGuidanceTest {
    private static final int BASE_X = 3150;
    private static final int BASE_Y = 3150;
    private static final int GROUND_PLANE = 0;

    @Test
    void isInLoadedScene_clientAndWorldLocation_handlesNullsPlaneAndExactBoundaries() {
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);
        Client client = fakeClient(worldView);
        Client missingWorldClient = fakeClient(null);

        assertFalse(LoadedSceneGuidance.isInLoadedScene(null, new WorldLocation(BASE_X, BASE_Y, GROUND_PLANE)));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(client, null));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(
            missingWorldClient, new WorldLocation(BASE_X, BASE_Y, GROUND_PLANE)));

        assertTrue(LoadedSceneGuidance.isInLoadedScene(client, new WorldLocation(BASE_X, BASE_Y, GROUND_PLANE)));
        assertTrue(LoadedSceneGuidance.isInLoadedScene(
            client,
            new WorldLocation(BASE_X + Constants.SCENE_SIZE - 1, BASE_Y + Constants.SCENE_SIZE - 1, GROUND_PLANE)));

        assertFalse(LoadedSceneGuidance.isInLoadedScene(client, new WorldLocation(BASE_X, BASE_Y, GROUND_PLANE + 1)));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(client, new WorldLocation(BASE_X - 1, BASE_Y, GROUND_PLANE)));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(client, new WorldLocation(BASE_X, BASE_Y - 1, GROUND_PLANE)));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(
            client, new WorldLocation(BASE_X + Constants.SCENE_SIZE, BASE_Y, GROUND_PLANE)));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(
            client, new WorldLocation(BASE_X, BASE_Y + Constants.SCENE_SIZE, GROUND_PLANE)));
    }

    @Test
    void isInLoadedScene_worldViewAndWorldPoint_handlesNullsPlaneAndExactBoundaries() {
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE);

        assertFalse(LoadedSceneGuidance.isInLoadedScene((WorldView) null, new WorldPoint(BASE_X, BASE_Y, GROUND_PLANE)));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(worldView, null));

        assertTrue(LoadedSceneGuidance.isInLoadedScene(worldView, new WorldPoint(BASE_X, BASE_Y, GROUND_PLANE)));
        assertTrue(LoadedSceneGuidance.isInLoadedScene(
            worldView,
            new WorldPoint(BASE_X + Constants.SCENE_SIZE - 1, BASE_Y + Constants.SCENE_SIZE - 1, GROUND_PLANE)));

        assertFalse(LoadedSceneGuidance.isInLoadedScene(worldView, new WorldPoint(BASE_X, BASE_Y, GROUND_PLANE + 1)));
        assertFalse(LoadedSceneGuidance.isInLoadedScene(
            worldView, new WorldPoint(BASE_X + Constants.SCENE_SIZE, BASE_Y, GROUND_PLANE)));
    }

    @Test
    void resolvePhase_liveSceneMembership_distinguishesExecuteFromTravel() {
        WorldLocation target = new WorldLocation(3200, 3200, GROUND_PLANE);
        WorldLocation player = new WorldLocation(3195, 3195, GROUND_PLANE);
        StepDefinition step = StepDefinition.builder(StepType.GO_TO, "Walk to target")
            .worldPoint(target).build();
        TaskDefinition activeTask = task("task").steps(List.of(step)).build();
        GuideCatalog catalog = GuideCatalog.of(List.of(activeTask), List.of(route("route", "task")));
        AccountState accountState = AccountState.builder().playerLocation(player).build();
        AutopilotSnapshot snapshot = new AutopilotEngine(catalog, new RequirementEvaluator(catalog))
            .evaluate(AutopilotRequest.builder("route", accountState).build());
        SessionViewSnapshot view = new SessionViewSnapshot(
            SessionPhase.SYNCED,
            Optional.of(snapshot),
            accountState);

        Client loadedClient = fakeClient(fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE));
        Client unloadedClient = fakeClient(fakeWorldView(3050, 3150, GROUND_PLANE));

        assertEquals(GuidancePhase.EXECUTE, LoadedSceneGuidance.resolvePhase(loadedClient, view));
        assertEquals(GuidancePhase.TRAVEL, LoadedSceneGuidance.resolvePhase(unloadedClient, view));
        assertThrows(NullPointerException.class, () -> LoadedSceneGuidance.resolvePhase(loadedClient, null));
    }

    private static Client fakeClient(WorldView worldView) {
        return (Client) Proxy.newProxyInstance(
            Client.class.getClassLoader(),
            new Class<?>[] {Client.class},
            (proxy, method, args) -> {
                if ("getTopLevelWorldView".equals(method.getName())) {
                    return worldView;
                }
                return defaultValue(method.getReturnType());
            });
    }

    private static WorldView fakeWorldView(int baseX, int baseY, int plane) {
        return (WorldView) Proxy.newProxyInstance(
            WorldView.class.getClassLoader(),
            new Class<?>[] {WorldView.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getId":
                        return WorldView.TOPLEVEL;
                    case "isTopLevel":
                        return true;
                    case "getPlane":
                        return plane;
                    case "getBaseX":
                        return baseX;
                    case "getBaseY":
                        return baseY;
                    case "getSizeX":
                    case "getSizeY":
                        return Constants.SCENE_SIZE;
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0.0f;
        }
        if (returnType == double.class) {
            return 0.0d;
        }
        return (byte) 0;
    }
}
