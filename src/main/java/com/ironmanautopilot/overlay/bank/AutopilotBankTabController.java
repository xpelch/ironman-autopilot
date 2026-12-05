package com.ironmanautopilot.overlay.bank;

import com.google.inject.Inject;
import com.ironmanautopilot.IronmanAutopilotConfig;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import net.runelite.api.Client;
import net.runelite.api.ScriptID;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.ItemQuantityMode;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.bank.BankSearch;

public final class AutopilotBankTabController {
    public static final String ACTION_VIEW_TAB = "View Ironman Autopilot";
    public static final String BANK_SEARCH_FILTER_CALLBACK = "bankSearchFilter";
    public static final String SEARCHING_TAG_TAB_CALLBACK = "getSearchingTagTab";

    private static final String TITLE_PREFIX = "Ironman Autopilot";
    private static final String BUTTON_NAME = "<col=ff981f>Ironman Autopilot</col>";
    private static final String OPTION_VIEW_TAG_TAB = "View tag tab";
    private static final String OPTION_OPEN_TAG_TAB = "Open tag tab";
    private static final String OPTION_VIEW_TAG_TABS = "View tag tabs";
    private static final String OPTION_SCROLL_UP = "Scroll up";
    private static final String OPTION_SCROLL_DOWN = "Scroll down";

    // Positioned directly right of Quest Helper's bank tab (x=408) and left of the bank close [X] button (x=460).
    static final int BUTTON_LEFT = 434;
    static final int BUTTON_TOP = 5;
    static final int BUTTON_WIDTH = 25;
    static final int BUTTON_HEIGHT = 25;
    private static final int ICON_INSET_LEFT = 1;
    private static final int ICON_INSET_TOP = 2;
    private static final int ICON_WIDTH = 23;
    private static final int ICON_HEIGHT = 21;

    // Native OSRS 25x25 bank header stone square sprites (same button style used by Quest Helper & bank header icons).
    private static final int BUTTON_SPRITE_INACTIVE = 195;
    private static final int BUTTON_SPRITE_ACTIVE = 196;
    private static final int PULSE_CYCLE_TICKS = 4;
    private static final int PULSE_HIGHLIGHT_TICKS = 2;

    private final Client client;
    private final IronmanAutopilotConfig config;
    private final AutopilotSession session;
    private final IntUnaryOperator canonicalizer;
    private final Runnable layoutBankAction;
    private final Runnable resetBankSearchAction;

    private boolean tabActive;
    private int pulseTick;
    private Optional<BankTabItemPlan> currentPlan = Optional.empty();
    private SessionViewSnapshot cachedSnapshot;
    private Widget attachedUniverse;
    private Widget borderWidget;
    private Widget toggleButtonWidget;

    @Inject
    public AutopilotBankTabController(
            Client client,
            ClientThread clientThread,
            ItemManager itemManager,
            BankSearch bankSearch,
            IronmanAutopilotConfig config,
            AutopilotSession session) {
        this(
                client,
                config,
                session,
                Objects.requireNonNull(itemManager, "itemManager")::canonicalize,
                createLayoutBankAction(
                        Objects.requireNonNull(clientThread, "clientThread"),
                        Objects.requireNonNull(bankSearch, "bankSearch")),
                createResetBankSearchAction(clientThread, bankSearch));
    }

    AutopilotBankTabController(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session,
            IntUnaryOperator canonicalizer,
            Runnable layoutBankAction) {
        this(client, config, session, canonicalizer, layoutBankAction, layoutBankAction);
    }

    AutopilotBankTabController(
            Client client,
            IronmanAutopilotConfig config,
            AutopilotSession session,
            IntUnaryOperator canonicalizer,
            Runnable layoutBankAction,
            Runnable resetBankSearchAction) {
        this.client = Objects.requireNonNull(client, "client");
        this.config = Objects.requireNonNull(config, "config");
        this.session = Objects.requireNonNull(session, "session");
        this.canonicalizer = Objects.requireNonNull(canonicalizer, "canonicalizer");
        this.layoutBankAction = Objects.requireNonNull(layoutBankAction, "layoutBankAction");
        this.resetBankSearchAction = Objects.requireNonNull(resetBankSearchAction, "resetBankSearchAction");
        syncPlan();
    }

    public void onWidgetLoaded(WidgetLoaded event) {
        if (event == null || event.getGroupId() != InterfaceID.BANKMAIN) {
            return;
        }

        syncPlan();
        Widget universe = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        if (universe == null) {
            return;
        }

        if (!shouldEnableTab()) {
            deactivateAndHide();
            return;
        }

        ensureToggleButton(universe);
        updateButtonVisuals();
    }

    public void onWidgetClosed(WidgetClosed event) {
        if (event == null || event.getGroupId() != InterfaceID.BANKMAIN) {
            return;
        }

        tabActive = false;
        pulseTick = 0;
        destroySyntheticWidgets();
    }

    public void onMenuOptionClicked(MenuOptionClicked event) {
        if (event == null) {
            return;
        }

        if (isToggleButtonClick(event)) {
            handleToggleClick(event);
            return;
        }

        if (!tabActive) {
            return;
        }

        if (isNativeBankTabClick(event)) {
            deactivateTab();
            layoutBankAction.run();
            return;
        }

        if (isNativeBankSearchClick(event)) {
            deactivateTab();
        }
    }

    public void onScriptCallbackEvent(ScriptCallbackEvent event) {
        if (event == null) {
            return;
        }

        String eventName = event.getEventName();
        if (SEARCHING_TAG_TAB_CALLBACK.equals(eventName)) {
            handleSearchingTagTabCallback();
            return;
        }

        if (BANK_SEARCH_FILTER_CALLBACK.equals(eventName)) {
            handleBankSearchFilterCallback();
        }
    }

    public void onScriptPreFired(ScriptPreFired event) {
        if (event != null && event.getScriptId() == ScriptID.BANKMAIN_SEARCH_TOGGLE && tabActive) {
            deactivateTab();
        }
    }

    public void onScriptPostFired(ScriptPostFired event) {
        if (event == null) {
            return;
        }

        int scriptId = event.getScriptId();
        // BANKMAIN_SEARCHING is invoked inside every BANKMAIN_BUILD before item filtering runs.
        if (scriptId == ScriptID.BANKMAIN_SEARCH_TOGGLE) {
            if (tabActive) {
                deactivateTab();
            }
            return;
        }

        if (scriptId != ScriptID.BANKMAIN_FINISHBUILDING && scriptId != ScriptID.BANKMAIN_BUILD) {
            return;
        }

        syncPlan();
        if (!shouldEnableTab()) {
            deactivateAndHide();
            return;
        }

        Widget universe = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        if (universe != null && !universe.isHidden()) {
            ensureToggleButton(universe);
            updateButtonVisuals();
        }

        if (tabActive) {
            updateBankTitle();
        }
    }

    public void onGameTick() {
        if (!isBankOpen() || borderWidget == null || borderWidget.isHidden()) {
            return;
        }

        if (!shouldPulse()) {
            if (pulseTick != 0) {
                pulseTick = 0;
                updateButtonVisuals();
            }
            return;
        }

        pulseTick = (pulseTick + 1) % PULSE_CYCLE_TICKS;
        borderWidget.setSpriteId(pulseTick < PULSE_HIGHLIGHT_TICKS ? BUTTON_SPRITE_ACTIVE : BUTTON_SPRITE_INACTIVE);
        borderWidget.revalidate();
    }

    public void onStateChanged() {
        syncPlan();
        boolean bankOpen = isBankOpen();

        if (!shouldEnableTab()) {
            boolean wasTabActive = tabActive;
            deactivateAndHide();
            if (wasTabActive && bankOpen) {
                layoutBankAction.run();
            }
            return;
        }

        if (!bankOpen) {
            return;
        }

        Widget universe = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        if (universe != null) {
            ensureToggleButton(universe);
            updateButtonVisuals();
        }

        if (tabActive) {
            layoutBankAction.run();
        }
    }

    public void shutDown() {
        boolean wasTabActive = tabActive;
        boolean bankOpen = isBankOpen();
        tabActive = false;
        pulseTick = 0;
        currentPlan = Optional.empty();
        cachedSnapshot = null;
        destroySyntheticWidgets();

        if (wasTabActive && bankOpen) {
            layoutBankAction.run();
        }
    }

    public boolean isTabActive() {
        return tabActive;
    }

    boolean shouldEnableTab() {
        return isSnapshotEligible(session.getViewSnapshot());
    }

    boolean shouldPulse() {
        SessionViewSnapshot snapshot = session.getViewSnapshot();
        if (tabActive || !isSnapshotEligible(snapshot)) {
            return false;
        }

        if (snapshot.resolveGuidancePhase() != GuidancePhase.PREP) {
            return false;
        }

        BankTabItemPlan plan = resolvePlanForSnapshot(snapshot);
        return plan.hasBankableMissingItems();
    }

    public Optional<BankTabItemPlan> getCurrentPlan() {
        return currentPlan;
    }

    private static Runnable createLayoutBankAction(ClientThread clientThread, BankSearch bankSearch) {
        return () -> clientThread.invoke(bankSearch::layoutBank);
    }

    private static Runnable createResetBankSearchAction(ClientThread clientThread, BankSearch bankSearch) {
        return () -> clientThread.invoke(() -> bankSearch.reset(true));
    }

    private boolean isSnapshotEligible(SessionViewSnapshot snapshot) {
        if (!config.showBankFilterTab() || !snapshot.isLoggedIn() || snapshot.isGuidancePaused()) {
            return false;
        }

        AutopilotSnapshot autopilot = snapshot.getAutopilotSnapshot().orElse(null);
        if (autopilot == null || autopilot.getActiveTask().isEmpty()) {
            return false;
        }

        GuidancePhase phase = snapshot.resolveGuidancePhase();
        return phase != GuidancePhase.INACTIVE && phase != GuidancePhase.YIELDED_TO_QUEST_HELPER;
    }

    private void syncPlan() {
        SessionViewSnapshot snapshot = session.getViewSnapshot();
        cachedSnapshot = snapshot;

        if (!isSnapshotEligible(snapshot)) {
            currentPlan = Optional.empty();
            return;
        }

        currentPlan = Optional.of(BankTabItemPlan.fromSnapshot(snapshot, canonicalizer));
    }

    private BankTabItemPlan resolvePlanForSnapshot(SessionViewSnapshot snapshot) {
        if (snapshot == cachedSnapshot && currentPlan.isPresent()) {
            return currentPlan.orElseThrow();
        }

        return BankTabItemPlan.fromSnapshot(snapshot, canonicalizer);
    }

    private void handleToggleClick(MenuOptionClicked event) {
        event.consume();
        syncPlan();

        if (!shouldEnableTab()) {
            deactivateAndHide();
            return;
        }

        tabActive = !tabActive;
        pulseTick = 0;
        updateButtonVisuals();
        resetBankSearchAction.run();
    }

    private void handleSearchingTagTabCallback() {
        if (!tabActive || !shouldEnableTab()) {
            return;
        }

        int[] intStack = client.getIntStack();
        int intStackSize = client.getIntStackSize();
        if (intStack != null && intStackSize >= 1 && intStackSize <= intStack.length) {
            intStack[intStackSize - 1] = 1;
        }
    }

    private void handleBankSearchFilterCallback() {
        if (!tabActive || !shouldEnableTab()) {
            return;
        }

        int[] intStack = client.getIntStack();
        int intStackSize = client.getIntStackSize();
        if (intStack == null || intStackSize < 2 || intStackSize > intStack.length) {
            return;
        }

        BankTabItemPlan plan = resolvePlanForSnapshot(session.getViewSnapshot());
        int rawItemId = intStack[intStackSize - 1];
        boolean matches = rawItemId >= 0
                && plan.getMatchingItemIds().contains(canonicalizer.applyAsInt(rawItemId));
        intStack[intStackSize - 2] = matches ? 1 : 0;
    }

    private boolean isToggleButtonClick(MenuOptionClicked event) {
        if (toggleButtonWidget == null || toggleButtonWidget.isHidden()) {
            return false;
        }

        Widget clickedWidget = event.getWidget();
        if (clickedWidget == toggleButtonWidget || clickedWidget == borderWidget) {
            return true;
        }

        return event.getParam1() == InterfaceID.Bankmain.UNIVERSE
                && (event.getParam0() == toggleButtonWidget.getIndex()
                        || (borderWidget != null && event.getParam0() == borderWidget.getIndex()))
                && ACTION_VIEW_TAB.equals(event.getMenuOption());
    }

    private boolean isNativeBankTabClick(MenuOptionClicked event) {
        String menuOption = event.getMenuOption();
        if (isBankTagScrollOption(menuOption)) {
            return false;
        }

        if (isBankTabComponent(event.getParam1()) || isBankTagMenuOption(menuOption)) {
            return true;
        }

        Widget clickedWidget = event.getWidget();
        if (clickedWidget == null) {
            return false;
        }

        return isBankTabComponent(clickedWidget.getId())
                || isBankTabParentComponent(clickedWidget.getParentId());
    }

    private static boolean isBankTabComponent(int componentId) {
        return componentId == InterfaceID.Bankmain.TABS
                || componentId == InterfaceID.Bankmain.ITEMS_CONTAINER
                || componentId == InterfaceID.Bankmain.BANKTAGS_DISPLAY_CONTAINER
                || componentId == InterfaceID.Bankmain.BANKTAGS_DISPLAY_ITEMS
                || componentId == InterfaceID.Bankmain.BANKTAGS_HEADERS;
    }

    private static boolean isBankTabParentComponent(int parentId) {
        return parentId == InterfaceID.Bankmain.TABS
                || parentId == InterfaceID.Bankmain.BANKTAGS_DISPLAY_CONTAINER
                || parentId == InterfaceID.Bankmain.BANKTAGS_DISPLAY_ITEMS
                || parentId == InterfaceID.Bankmain.BANKTAGS_HEADERS;
    }

    private static boolean isBankTagMenuOption(String menuOption) {
        return OPTION_VIEW_TAG_TAB.equals(menuOption)
                || OPTION_OPEN_TAG_TAB.equals(menuOption)
                || OPTION_VIEW_TAG_TABS.equals(menuOption);
    }

    private static boolean isBankTagScrollOption(String menuOption) {
        return OPTION_SCROLL_UP.equals(menuOption) || OPTION_SCROLL_DOWN.equals(menuOption);
    }

    private boolean isNativeBankSearchClick(MenuOptionClicked event) {
        int componentId = event.getParam1();
        if (componentId == InterfaceID.Bankmain.SEARCH || componentId == InterfaceID.Bankmain.SEARCH_GRAPHIC) {
            return true;
        }

        Widget clickedWidget = event.getWidget();
        if (clickedWidget == null) {
            return false;
        }

        int clickedId = clickedWidget.getId();
        return clickedId == InterfaceID.Bankmain.SEARCH || clickedId == InterfaceID.Bankmain.SEARCH_GRAPHIC;
    }

    private boolean isBankOpen() {
        Widget universe = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        return universe != null && !universe.isHidden();
    }

    private void ensureToggleButton(Widget universe) {
        if (attachedUniverse != universe || borderWidget == null || toggleButtonWidget == null) {
            borderWidget = universe.createChild(WidgetType.GRAPHIC);
            toggleButtonWidget = universe.createChild(WidgetType.GRAPHIC);
            attachedUniverse = universe;
        }

        configureBorderWidget(borderWidget);
        configureToggleButtonWidget(toggleButtonWidget);
    }

    private void configureBorderWidget(Widget widget) {
        widget.setOriginalX(BUTTON_LEFT);
        widget.setOriginalY(BUTTON_TOP);
        widget.setOriginalWidth(BUTTON_WIDTH);
        widget.setOriginalHeight(BUTTON_HEIGHT);
        widget.setXPositionMode(WidgetPositionMode.ABSOLUTE_LEFT);
        widget.setYPositionMode(WidgetPositionMode.ABSOLUTE_TOP);
        widget.setWidthMode(WidgetSizeMode.ABSOLUTE);
        widget.setHeightMode(WidgetSizeMode.ABSOLUTE);
        widget.setSpriteId(tabActive ? BUTTON_SPRITE_ACTIVE : BUTTON_SPRITE_INACTIVE);
        widget.setName(BUTTON_NAME);
        widget.setAction(0, ACTION_VIEW_TAB);
        widget.setHasListener(true);
        widget.setNoClickThrough(true);
        widget.setOnOpListener((JavaScriptCallback) scriptEvent -> { });
        widget.setHidden(false);
        widget.revalidate();
    }

    private void configureToggleButtonWidget(Widget widget) {
        widget.setOriginalX(BUTTON_LEFT + ICON_INSET_LEFT);
        widget.setOriginalY(BUTTON_TOP + ICON_INSET_TOP);
        widget.setOriginalWidth(ICON_WIDTH);
        widget.setOriginalHeight(ICON_HEIGHT);
        widget.setXPositionMode(WidgetPositionMode.ABSOLUTE_LEFT);
        widget.setYPositionMode(WidgetPositionMode.ABSOLUTE_TOP);
        widget.setWidthMode(WidgetSizeMode.ABSOLUTE);
        widget.setHeightMode(WidgetSizeMode.ABSOLUTE);
        widget.setItemId(ItemID.IRONMAN_HELM);
        widget.setItemQuantity(1);
        widget.setItemQuantityMode(ItemQuantityMode.NEVER);
        widget.setBorderType(1);
        widget.setName(BUTTON_NAME);
        widget.setAction(0, ACTION_VIEW_TAB);
        widget.setHasListener(true);
        widget.setNoClickThrough(true);
        // OSRS builds menu entries for dynamic widget actions only when an op listener is attached.
        widget.setOnOpListener((JavaScriptCallback) scriptEvent -> { });
        widget.setHidden(false);
        widget.revalidate();
    }

    private void updateButtonVisuals() {
        if (borderWidget == null || toggleButtonWidget == null || toggleButtonWidget.isHidden()) {
            return;
        }

        if (tabActive) {
            borderWidget.setSpriteId(BUTTON_SPRITE_ACTIVE);
        } else if (shouldPulse()) {
            borderWidget.setSpriteId(pulseTick < PULSE_HIGHLIGHT_TICKS ? BUTTON_SPRITE_ACTIVE : BUTTON_SPRITE_INACTIVE);
        } else {
            borderWidget.setSpriteId(BUTTON_SPRITE_INACTIVE);
        }

        borderWidget.revalidate();
    }

    private void updateBankTitle() {
        Widget titleWidget = client.getWidget(InterfaceID.Bankmain.TITLE);
        if (titleWidget == null) {
            return;
        }

        String taskTitle = currentPlan.map(BankTabItemPlan::getActiveTaskTitle).orElse("");
        String fullTitle = taskTitle.isEmpty() ? TITLE_PREFIX : TITLE_PREFIX + ": " + taskTitle;
        titleWidget.setText(fullTitle);
    }

    private void deactivateTab() {
        tabActive = false;
        pulseTick = 0;
        updateButtonVisuals();
    }

    private void deactivateAndHide() {
        tabActive = false;
        pulseTick = 0;
        hideSyntheticWidgets();
    }

    private void hideSyntheticWidgets() {
        if (toggleButtonWidget != null) {
            toggleButtonWidget.setHidden(true);
            toggleButtonWidget.setAction(0, null);
            toggleButtonWidget.setHasListener(false);
            toggleButtonWidget.setOnOpListener((Object[]) null);
            toggleButtonWidget.revalidate();
        }
        if (borderWidget != null) {
            borderWidget.setHidden(true);
            borderWidget.revalidate();
        }
    }

    private void destroySyntheticWidgets() {
        hideSyntheticWidgets();
        toggleButtonWidget = null;
        borderWidget = null;
        attachedUniverse = null;
    }
}
