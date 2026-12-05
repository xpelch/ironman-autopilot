package com.ironmanautopilot.overlay.highlight;

import static com.ironmanautopilot.TestFixtures.route;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountStateTracker;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.BankCacheStore;
import com.ironmanautopilot.state.ClientStateReader;
import com.ironmanautopilot.state.InMemoryProfileStorage;
import com.ironmanautopilot.state.NavigationTargetSink;
import com.ironmanautopilot.state.TaskOverrideStore;
import java.awt.Rectangle;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;

final class HighlightTestSupport {
    private static final String ROUTE_ID = "highlight-route";

    private HighlightTestSupport() {
    }

    static IronmanAutopilotConfig config(boolean showWidgetHighlights) {
        return new IronmanAutopilotConfig() {
            @Override
            public boolean showWidgetHighlights() {
                return showWidgetHighlights;
            }
        };
    }

    static WorldView worldView(int baseX, int baseY, int plane) {
        return (WorldView) Proxy.newProxyInstance(
            WorldView.class.getClassLoader(),
            new Class<?>[] {WorldView.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getId":
                        return WorldView.TOPLEVEL;
                    case "getPlane":
                        return plane;
                    case "isTopLevel":
                        return true;
                    case "getBaseX":
                        return baseX;
                    case "getBaseY":
                        return baseY;
                    case "getSizeX":
                    case "getSizeY":
                        return Constants.SCENE_SIZE;
                    case "equals":
                        return proxy == args[0];
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    case "toString":
                        return "FakeWorldView(" + baseX + "," + baseY + "," + plane + ")";
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    static Widget widget(Rectangle bounds, boolean hidden, String text, Widget[] dynamicChildren) {
        return (Widget) Proxy.newProxyInstance(
            Widget.class.getClassLoader(),
            new Class<?>[] {Widget.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getBounds":
                        return bounds == null ? null : new Rectangle(bounds);
                    case "isHidden":
                        return hidden;
                    case "getText":
                        return text;
                    case "getDynamicChildren":
                        return dynamicChildren == null ? null : dynamicChildren.clone();
                    case "equals":
                        return proxy == args[0];
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    case "toString":
                        return "FakeWidget(" + text + ")";
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    static Widget spellWidget(Rectangle bounds, boolean hidden) {
        return widget(bounds, hidden, "", null);
    }

    static Widget dialogOption(String text, Rectangle bounds, boolean hidden) {
        return widget(bounds, hidden, text, null);
    }

    static Widget dialogContainer(boolean hidden, Widget... children) {
        return widget(new Rectangle(0, 0, 300, 140), hidden, "", children);
    }

    static Client fakeClient(WorldView worldView, Map<Integer, Integer> varbits, Map<Integer, Widget> widgets) {
        Map<Integer, Integer> varbitCopy = new HashMap<>(varbits);
        Map<Integer, Widget> widgetCopy = new HashMap<>(widgets);

        return (Client) Proxy.newProxyInstance(
            Client.class.getClassLoader(),
            new Class<?>[] {Client.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getTopLevelWorldView":
                        return worldView;
                    case "getVarbitValue":
                        if (args != null && args.length == 1 && args[0] instanceof Integer) {
                            return varbitCopy.getOrDefault((Integer) args[0], 0);
                        }
                        return 0;
                    case "getWidget":
                        if (args != null && args.length == 1 && args[0] instanceof Integer) {
                            return widgetCopy.get((Integer) args[0]);
                        }
                        return null;
                    case "equals":
                        return proxy == args[0];
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    case "toString":
                        return "FakeClient";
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
        if (returnType == byte.class) {
            return (byte) 0;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == char.class) {
            return '\0';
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
        return null;
    }

    static final class SessionHarness {
        final AutopilotSession session;
        private final AccountStateTracker tracker;
        private final MutableStateReader stateReader;

        SessionHarness(TaskDefinition task) {
            GuideCatalog catalog = GuideCatalog.of(List.of(task), List.of(route(ROUTE_ID, task.getId())));
            Gson gson = new GsonBuilder().create();
            InMemoryProfileStorage storage = new InMemoryProfileStorage();
            stateReader = new MutableStateReader();
            tracker = new AccountStateTracker(
                catalog,
                stateReader,
                new AccountStateTracker.ProfileDependencies(
                    new BankCacheStore(storage, gson),
                    new TaskOverrideStore(storage, gson),
                    Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)));
            session = new AutopilotSession(
                catalog,
                new AutopilotEngine(catalog, new RequirementEvaluator(catalog)),
                new AutopilotSession.RuntimeCollaborators(tracker, new NoOpNavigationSink()));
            session.configure(ROUTE_ID, false);
        }

        SessionHarness skillLevel(Skill skill, int level) {
            stateReader.skillLevels.put(skill, level);
            return this;
        }

        SessionHarness questState(Quest quest, QuestState state) {
            stateReader.questStates.put(quest, state);
            return this;
        }

        SessionHarness playerLocation(WorldLocation location) {
            stateReader.playerLocation = Optional.ofNullable(location);
            return this;
        }

        SessionHarness syncBank(Map<Integer, Integer> bankItems) {
            stateReader.bankOpen = true;
            tracker.onItemContainerChanged(InventoryID.BANK, () -> bankItems);
            return this;
        }

        void startAndSync() {
            session.onLoggedIn();
            session.onGameTick();
        }
    }

    private static final class MutableStateReader implements ClientStateReader {
        private final Map<Skill, Integer> skillLevels = new EnumMap<>(Skill.class);
        private final Map<Quest, QuestState> questStates = new EnumMap<>(Quest.class);
        private final Map<Integer, Integer> inventory = new HashMap<>();
        private Optional<WorldLocation> playerLocation = Optional.empty();
        private boolean bankOpen;

        @Override
        public boolean isLoggedIn() {
            return true;
        }

        @Override
        public boolean isBankOpen() {
            return bankOpen;
        }

        @Override
        public int getRealSkillLevel(Skill skill) {
            return skillLevels.getOrDefault(skill, 1);
        }

        @Override
        public int getSkillExperience(Skill skill) {
            return 0;
        }

        @Override
        public QuestState getQuestState(Quest quest) {
            return questStates.getOrDefault(quest, QuestState.NOT_STARTED);
        }

        @Override
        public int getVarbitValue(int varbitId) {
            return 0;
        }

        @Override
        public int getVarpValue(int varpId) {
            return 0;
        }

        @Override
        public Optional<Map<Integer, Integer>> readItemContainer(int inventoryId) {
            return inventoryId == InventoryID.INV ? Optional.of(inventory) : Optional.empty();
        }

        @Override
        public Optional<WorldLocation> getPlayerLocation() {
            return playerLocation;
        }
    }

    private static final class NoOpNavigationSink implements NavigationTargetSink {
        @Override
        public void publishTarget(WorldLocation target) {
        }

        @Override
        public void clear() {
        }

        @Override
        public void onTargetConsumerUnavailable() {
        }

        @Override
        public void onTargetConsumerAvailable() {
        }
    }
}
