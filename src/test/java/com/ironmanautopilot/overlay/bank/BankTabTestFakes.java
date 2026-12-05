package com.ironmanautopilot.overlay.bank;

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
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.widgets.Widget;

final class BankTabTestFakes {
    private BankTabTestFakes() {
    }

    static MenuOptionClicked menuClick(Widget widget, String option, int param0, int param1) {
        MenuEntry entry = (MenuEntry) Proxy.newProxyInstance(
                MenuEntry.class.getClassLoader(),
                new Class<?>[]{MenuEntry.class},
                (proxy, method, arguments) -> handleMenuEntryCall(proxy, method, arguments, widget, option, param0, param1));
        return new MenuOptionClicked(entry);
    }

    private static Object handleMenuEntryCall(
            Object proxy,
            Method method,
            Object[] arguments,
            Widget widget,
            String option,
            int param0,
            int param1) {
        switch (method.getName()) {
            case "getWidget":
                return widget;
            case "getOption":
                return option;
            case "getTarget":
                return "";
            case "getParam0":
                return param0;
            case "getParam1":
                return param1;
            case "getType":
                return MenuAction.CC_OP;
            case "equals":
                return arguments != null && arguments.length == 1 && proxy == arguments[0];
            case "hashCode":
                return System.identityHashCode(proxy);
            case "toString":
                return "FakeMenuEntry[" + option + "]";
            default:
                return defaultValueFor(method.getReturnType());
        }
    }

    static Object defaultValueFor(Class<?> returnType) {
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
        if (returnType == double.class) {
            return 0.0d;
        }
        if (returnType == float.class) {
            return 0.0f;
        }
        if (returnType == short.class) {
            return (short) 0;
        }
        if (returnType == byte.class) {
            return (byte) 0;
        }
        if (returnType == char.class) {
            return '\0';
        }
        return null;
    }

    static final class ToggleableConfig implements IronmanAutopilotConfig {
        private boolean showBankFilterTab = true;

        void setShowBankFilterTab(boolean enabled) {
            showBankFilterTab = enabled;
        }

        @Override
        public boolean showBankFilterTab() {
            return showBankFilterTab;
        }
    }

    static final class FakeWidget {
        private final int componentId;
        private final int parentId;
        private final int childIndex;
        private final Widget proxy;
        private final List<FakeWidget> children = new ArrayList<>();

        private int widgetType;
        private boolean hidden;
        private String text = "";
        private int textColor;
        private int opacity;
        private int spriteId = -1;
        private int itemId = -1;
        private int itemQuantity;
        private int itemQuantityMode;
        private int borderType;
        private String name = "";
        private String[] actions = new String[10];
        private boolean hasListener;
        private Object[] onOpListener;
        private boolean filled;
        private boolean noClickThrough;
        private int originalX;
        private int originalY;
        private int originalWidth;
        private int originalHeight;
        private int xPositionMode;
        private int yPositionMode;
        private int widthMode;
        private int heightMode;
        private Rectangle bounds = new Rectangle(0, 0, 0, 0);
        private int revalidateCount;

        FakeWidget(int componentId) {
            this(componentId, -1, -1, 0);
        }

        FakeWidget(int componentId, int parentId) {
            this(componentId, parentId, -1, 0);
        }

        private FakeWidget(int componentId, int parentId, int childIndex, int widgetType) {
            this.componentId = componentId;
            this.parentId = parentId;
            this.childIndex = childIndex;
            this.widgetType = widgetType;
            this.proxy = (Widget) Proxy.newProxyInstance(
                    Widget.class.getClassLoader(),
                    new Class<?>[]{Widget.class},
                    this::invoke);
        }

        Widget asWidget() {
            return proxy;
        }

        FakeWidget withBounds(Rectangle widgetBounds) {
            bounds = new Rectangle(widgetBounds);
            return this;
        }

        FakeWidget withHidden(boolean widgetHidden) {
            hidden = widgetHidden;
            return this;
        }

        List<FakeWidget> children() {
            return List.copyOf(children);
        }

        int widgetType() {
            return widgetType;
        }

        boolean isHidden() {
            return hidden;
        }

        String text() {
            return text;
        }

        int textColor() {
            return textColor;
        }

        int opacity() {
            return opacity;
        }

        int spriteId() {
            return spriteId;
        }

        int itemId() {
            return itemId;
        }

        int itemQuantityMode() {
            return itemQuantityMode;
        }

        int borderType() {
            return borderType;
        }

        int originalX() {
            return originalX;
        }

        int originalY() {
            return originalY;
        }

        String actionAt(int slotIndex) {
            return slotIndex >= 0 && slotIndex < actions.length ? actions[slotIndex] : null;
        }

        boolean hasListener() {
            return hasListener;
        }

        Object[] onOpListener() {
            return onOpListener;
        }

        int revalidateCount() {
            return revalidateCount;
        }

        private Object invoke(Object targetProxy, Method method, Object[] arguments) {
            String methodName = method.getName();
            switch (methodName) {
                case "getId":
                    return componentId;
                case "getParentId":
                    return parentId;
                case "getIndex":
                    return childIndex;
                case "getType":
                    return widgetType;
                case "setType":
                    widgetType = (Integer) arguments[0];
                    return null;
                case "isHidden":
                    return hidden;
                case "setHidden":
                    hidden = (Boolean) arguments[0];
                    return targetProxy;
                case "getText":
                    return text;
                case "setText":
                    text = (String) arguments[0];
                    return targetProxy;
                case "getTextColor":
                    return textColor;
                case "setTextColor":
                    textColor = (Integer) arguments[0];
                    return targetProxy;
                case "getOpacity":
                    return opacity;
                case "setOpacity":
                    opacity = (Integer) arguments[0];
                    return targetProxy;
                case "getSpriteId":
                    return spriteId;
                case "setSpriteId":
                    spriteId = (Integer) arguments[0];
                    return targetProxy;
                case "getItemId":
                    return itemId;
                case "setItemId":
                    itemId = (Integer) arguments[0];
                    return targetProxy;
                case "getItemQuantity":
                    return itemQuantity;
                case "setItemQuantity":
                    itemQuantity = (Integer) arguments[0];
                    return targetProxy;
                case "getItemQuantityMode":
                    return itemQuantityMode;
                case "setItemQuantityMode":
                    itemQuantityMode = (Integer) arguments[0];
                    return targetProxy;
                case "getBorderType":
                    return borderType;
                case "setBorderType":
                    borderType = (Integer) arguments[0];
                    return null;
                case "getName":
                    return name;
                case "setName":
                    name = (String) arguments[0];
                    return targetProxy;
                case "getActions":
                    return actions.clone();
                case "setAction":
                    int actionIndex = (Integer) arguments[0];
                    if (actionIndex >= actions.length) {
                        actions = Arrays.copyOf(actions, actionIndex + 1);
                    }
                    actions[actionIndex] = (String) arguments[1];
                    return null;
                case "hasListener":
                    return hasListener;
                case "setHasListener":
                    hasListener = (Boolean) arguments[0];
                    return targetProxy;
                case "getOnOpListener":
                    return onOpListener;
                case "setOnOpListener":
                    onOpListener = (Object[]) arguments[0];
                    return null;
                case "isFilled":
                    return filled;
                case "setFilled":
                    filled = (Boolean) arguments[0];
                    return targetProxy;
                case "getNoClickThrough":
                    return noClickThrough;
                case "setNoClickThrough":
                    noClickThrough = (Boolean) arguments[0];
                    return targetProxy;
                case "getOriginalX":
                    return originalX;
                case "setOriginalX":
                    originalX = (Integer) arguments[0];
                    return targetProxy;
                case "getOriginalY":
                    return originalY;
                case "setOriginalY":
                    originalY = (Integer) arguments[0];
                    return targetProxy;
                case "getOriginalWidth":
                    return originalWidth;
                case "setOriginalWidth":
                    originalWidth = (Integer) arguments[0];
                    return targetProxy;
                case "getOriginalHeight":
                    return originalHeight;
                case "setOriginalHeight":
                    originalHeight = (Integer) arguments[0];
                    return targetProxy;
                case "getXPositionMode":
                    return xPositionMode;
                case "setXPositionMode":
                    xPositionMode = (Integer) arguments[0];
                    return targetProxy;
                case "getYPositionMode":
                    return yPositionMode;
                case "setYPositionMode":
                    yPositionMode = (Integer) arguments[0];
                    return targetProxy;
                case "getWidthMode":
                    return widthMode;
                case "setWidthMode":
                    widthMode = (Integer) arguments[0];
                    return targetProxy;
                case "getHeightMode":
                    return heightMode;
                case "setHeightMode":
                    heightMode = (Integer) arguments[0];
                    return targetProxy;
                case "getBounds":
                    return new Rectangle(bounds);
                case "getWidth":
                    return bounds.width;
                case "getHeight":
                    return bounds.height;
                case "createChild":
                    return createChildWidget(arguments);
                case "getDynamicChildren":
                    return children.stream().map(FakeWidget::asWidget).toArray(Widget[]::new);
                case "revalidate":
                    revalidateCount++;
                    return null;
                case "equals":
                    return targetProxy == arguments[0];
                case "hashCode":
                    return System.identityHashCode(targetProxy);
                case "toString":
                    return "FakeWidget[id=" + componentId + ", index=" + childIndex + "]";
                default:
                    if (method.getReturnType() == Widget.class) {
                        return targetProxy;
                    }
                    return defaultValueFor(method.getReturnType());
            }
        }

        private Widget createChildWidget(Object[] arguments) {
            int nextIndex;
            int childType;
            if (arguments.length == 1) {
                nextIndex = children.size();
                childType = (Integer) arguments[0];
            } else {
                nextIndex = (Integer) arguments[0];
                childType = (Integer) arguments[1];
            }

            FakeWidget child = new FakeWidget(componentId, componentId, nextIndex, childType);
            children.add(child);
            return child.asWidget();
        }
    }

    static final class FakeBankClient {
        private final Map<Integer, FakeWidget> widgetsById = new HashMap<>();
        private final Client proxy;

        private int[] intStack = new int[0];
        private int intStackSize;
        private int canvasWidth;
        private int canvasHeight;

        FakeBankClient() {
            proxy = (Client) Proxy.newProxyInstance(
                    Client.class.getClassLoader(),
                    new Class<?>[]{Client.class},
                    this::invoke);
        }

        Client asClient() {
            return proxy;
        }

        FakeWidget putWidget(int componentId, FakeWidget widget) {
            widgetsById.put(componentId, widget);
            return widget;
        }

        void removeWidget(int componentId) {
            widgetsById.remove(componentId);
        }

        void setIntStack(int[] stack, int stackSize) {
            intStack = stack;
            intStackSize = stackSize;
        }

        void setCanvasSize(int width, int height) {
            canvasWidth = width;
            canvasHeight = height;
        }

        private Object invoke(Object targetProxy, Method method, Object[] arguments) {
            switch (method.getName()) {
                case "getWidget":
                    if (arguments != null && arguments.length == 1 && arguments[0] instanceof Integer) {
                        FakeWidget widget = widgetsById.get(arguments[0]);
                        return widget == null ? null : widget.asWidget();
                    }
                    return null;
                case "getIntStack":
                    return intStack;
                case "getIntStackSize":
                    return intStackSize;
                case "getCanvasWidth":
                    return canvasWidth;
                case "getCanvasHeight":
                    return canvasHeight;
                case "getGameState":
                    return GameState.LOGGED_IN;
                case "isClientThread":
                    return Boolean.TRUE;
                case "equals":
                    return targetProxy == arguments[0];
                case "hashCode":
                    return System.identityHashCode(targetProxy);
                case "toString":
                    return "FakeBankClient";
                default:
                    return defaultValueFor(method.getReturnType());
            }
        }
    }

    static final class BankTabSessionFixture {
        private static final String ROUTE_ID = "bank-tab-route";

        final AutopilotSession session;
        private final AccountStateTracker tracker;
        private final MutableStateReader stateReader;

        BankTabSessionFixture(TaskDefinition task) {
            this(task, Map.of(), Map.of(), Map.of());
        }

        BankTabSessionFixture(
                TaskDefinition task,
                Map<Integer, Integer> inventoryItems,
                Map<Integer, Integer> equipmentItems,
                Map<Quest, QuestState> questStates) {
            GuideCatalog catalog = GuideCatalog.of(List.of(task), List.of(route(ROUTE_ID, task.getId())));
            Gson gson = new GsonBuilder().create();
            InMemoryProfileStorage storage = new InMemoryProfileStorage();
            stateReader = new MutableStateReader(inventoryItems, equipmentItems, questStates);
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

        void publishInitialSnapshot() {
            session.onLoggedIn();
            session.onGameTick();
        }

        void syncBank(Map<Integer, Integer> bankItems) {
            stateReader.bankOpen = true;
            tracker.onItemContainerChanged(InventoryID.BANK, () -> bankItems);
            session.onGameTick();
        }

        void updateInventory(Map<Integer, Integer> inventoryItems) {
            stateReader.inventory = Map.copyOf(inventoryItems);
            tracker.onItemContainerChanged(InventoryID.INV, () -> stateReader.inventory);
            session.onGameTick();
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

    private static final class MutableStateReader implements ClientStateReader {
        private Map<Integer, Integer> inventory;
        private final Map<Integer, Integer> equipment;
        private final Map<Quest, QuestState> quests;
        private boolean bankOpen;

        private MutableStateReader(
                Map<Integer, Integer> inventory,
                Map<Integer, Integer> equipment,
                Map<Quest, QuestState> quests) {
            this.inventory = Map.copyOf(inventory);
            this.equipment = Map.copyOf(equipment);
            this.quests = Map.copyOf(quests);
        }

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
            return 1;
        }

        @Override
        public int getSkillExperience(Skill skill) {
            return 0;
        }

        @Override
        public QuestState getQuestState(Quest quest) {
            return quests.getOrDefault(quest, QuestState.NOT_STARTED);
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
            if (inventoryId == InventoryID.INV) {
                return Optional.of(inventory);
            }
            if (inventoryId == InventoryID.WORN) {
                return Optional.of(equipment);
            }
            return Optional.empty();
        }

        @Override
        public Optional<WorldLocation> getPlayerLocation() {
            return Optional.empty();
        }
    }
}
