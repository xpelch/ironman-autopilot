package com.ironmanautopilot.overlay.bank;

import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.overlay.bank.BankTabTestFakes.menuClick;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.BankTabSessionFixture;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.FakeBankClient;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.FakeWidget;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.ToggleableConfig;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntUnaryOperator;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.ScriptID;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.ItemQuantityMode;
import net.runelite.api.widgets.WidgetType;
import org.junit.jupiter.api.Test;

final class AutopilotBankTabControllerTest {
    private static final Rectangle BANK_BOUNDS = new Rectangle(12, 24, 488, 320);

    @Test
    void onWidgetLoaded_bankMainWhenEligible_createsToggleButtonAndBorderOnUniverse() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();

        assertEquals(2, universe.children().size());
        FakeWidget borderWidget = universe.children().get(0);
        FakeWidget toggleWidget = universe.children().get(1);
        assertEquals(WidgetType.GRAPHIC, borderWidget.widgetType());
        assertEquals(AutopilotBankTabController.BUTTON_LEFT, borderWidget.originalX());
        assertEquals(AutopilotBankTabController.BUTTON_TOP, borderWidget.originalY());
        assertEquals(AutopilotBankTabController.ACTION_VIEW_TAB, borderWidget.actionAt(0));
        assertFalse(borderWidget.isHidden());
        assertEquals(WidgetType.GRAPHIC, toggleWidget.widgetType());
        assertEquals(ItemID.IRONMAN_HELM, toggleWidget.itemId());
        assertEquals(ItemQuantityMode.NEVER, toggleWidget.itemQuantityMode());
        assertEquals(1, toggleWidget.borderType());
        assertEquals(AutopilotBankTabController.ACTION_VIEW_TAB, toggleWidget.actionAt(0));
        assertTrue(toggleWidget.hasListener());
        assertFalse(toggleWidget.isHidden());
    }

    @Test
    void onWidgetLoaded_bankMainWhenIneligible_createsNoSyntheticWidgets() {
        Harness harness = createPrepHarness();
        harness.config.setShowBankFilterTab(false);

        FakeWidget universe = harness.openBank();

        assertTrue(universe.children().isEmpty());
        assertFalse(harness.controller.isTabActive());
    }

    @Test
    void onScriptCallbackEvent_bankSearchFilterWhenActive_writesOneForMatchAndZeroForNonMatch() {
        Harness harness = createPrepHarness(
                rawItemId -> rawItemId == ItemID.AMULET_OF_GLORY_3 ? ItemID.AMULET_OF_GLORY_4 : rawItemId);
        FakeWidget universe = harness.openBank();
        FakeWidget toggleWidget = universe.children().get(1);
        harness.controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));

        assertTrue(harness.controller.isTabActive());
        assertEquals(1, harness.resetSearchCount.get());
        assertEquals(0, harness.layoutCount.get());

        int[] tagTabStack = {0};
        harness.client.setIntStack(tagTabStack, 1);
        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.SEARCHING_TAG_TAB_CALLBACK));
        assertEquals(1, tagTabStack[0]);

        int[] matchingStack = {-1, ItemID.COINS};
        harness.client.setIntStack(matchingStack, 2);
        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK));
        assertEquals(1, matchingStack[0]);

        int[] canonicalizedMatchStack = {-1, ItemID.AMULET_OF_GLORY_3};
        harness.client.setIntStack(canonicalizedMatchStack, 2);
        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK));
        assertEquals(1, canonicalizedMatchStack[0]);

        int[] nonMatchingStack = {-1, ItemID.SHARK};
        harness.client.setIntStack(nonMatchingStack, 2);
        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK));
        assertEquals(0, nonMatchingStack[0]);
    }

    @Test
    void onScriptCallbackEvent_bankSearchFilterWhenInactive_leavesIntStackUntouched() {
        Harness harness = createPrepHarness();
        harness.openBank();
        int[] untouchedStack = {42, ItemID.COINS};
        harness.client.setIntStack(untouchedStack, 2);

        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK));

        assertFalse(harness.controller.isTabActive());
        assertEquals(42, untouchedStack[0]);
    }

    @Test
    void onMenuOptionClicked_toggleButtonTwice_togglesTabConsumesEventAndResetsBankSearch() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        FakeWidget toggleWidget = universe.children().get(1);

        MenuOptionClicked activateClick = menuClick(
                toggleWidget.asWidget(),
                AutopilotBankTabController.ACTION_VIEW_TAB,
                1,
                InterfaceID.Bankmain.UNIVERSE);
        harness.controller.onMenuOptionClicked(activateClick);

        assertTrue(activateClick.isConsumed());
        assertTrue(harness.controller.isTabActive());
        assertEquals(1, harness.resetSearchCount.get());
        assertEquals(0, harness.layoutCount.get());

        MenuOptionClicked deactivateClick = menuClick(
                toggleWidget.asWidget(),
                AutopilotBankTabController.ACTION_VIEW_TAB,
                1,
                InterfaceID.Bankmain.UNIVERSE);
        harness.controller.onMenuOptionClicked(deactivateClick);

        assertTrue(deactivateClick.isConsumed());
        assertFalse(harness.controller.isTabActive());
        assertEquals(2, harness.resetSearchCount.get());
        assertEquals(0, harness.layoutCount.get());
    }

    @Test
    void onMenuOptionClicked_nativeBankTabAndSearch_deactivatesActiveTab() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        FakeWidget toggleWidget = universe.children().get(1);
        harness.controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));
        FakeWidget nativeTabWidget = new FakeWidget(InterfaceID.Bankmain.TABS);

        harness.controller.onMenuOptionClicked(
                menuClick(nativeTabWidget.asWidget(), "View all items", 10, InterfaceID.Bankmain.TABS));

        assertFalse(harness.controller.isTabActive());
        assertEquals(1, harness.resetSearchCount.get());
        assertEquals(1, harness.layoutCount.get());

        harness.controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));
        assertTrue(harness.controller.isTabActive());

        FakeWidget searchWidget = new FakeWidget(InterfaceID.Bankmain.SEARCH);
        harness.controller.onMenuOptionClicked(
                menuClick(searchWidget.asWidget(), "Search", -1, InterfaceID.Bankmain.SEARCH));

        assertFalse(harness.controller.isTabActive());
    }

    @Test
    void onMenuOptionClicked_bankTagsTabClick_deactivatesActiveTabWithoutReactingToItemsOrScroll() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        activateTab(harness, universe);

        FakeWidget bankItemWidget = new FakeWidget(InterfaceID.Bankmain.ITEMS, InterfaceID.Bankmain.ITEMS);
        harness.controller.onMenuOptionClicked(
                menuClick(bankItemWidget.asWidget(), "Withdraw-1", 0, InterfaceID.Bankmain.ITEMS));
        assertTrue(harness.controller.isTabActive());

        FakeWidget scrollbarWidget = new FakeWidget(
                InterfaceID.Bankmain.SCROLLBAR,
                InterfaceID.Bankmain.ITEMS_CONTAINER);
        harness.controller.onMenuOptionClicked(
                menuClick(scrollbarWidget.asWidget(), "", 0, InterfaceID.Bankmain.SCROLLBAR));
        assertTrue(harness.controller.isTabActive());

        FakeWidget tagScrollWidget = new FakeWidget(
                InterfaceID.Bankmain.ITEMS_CONTAINER,
                InterfaceID.Bankmain.ITEMS_CONTAINER);
        harness.controller.onMenuOptionClicked(
                menuClick(tagScrollWidget.asWidget(), "Scroll up", 1, InterfaceID.Bankmain.ITEMS_CONTAINER));
        assertTrue(harness.controller.isTabActive());

        FakeWidget bankTagTabWidget = new FakeWidget(
                InterfaceID.Bankmain.ITEMS_CONTAINER,
                InterfaceID.Bankmain.ITEMS_CONTAINER);
        harness.controller.onMenuOptionClicked(
                menuClick(bankTagTabWidget.asWidget(), "View tag tab", 2, InterfaceID.Bankmain.ITEMS_CONTAINER));
        assertFalse(harness.controller.isTabActive());

        activateTab(harness, universe);
        harness.controller.onMenuOptionClicked(menuClick(null, "Open tag tab", 0, 0));
        assertFalse(harness.controller.isTabActive());

        activateTab(harness, universe);
        FakeWidget bankTagsHeaderChild = new FakeWidget(0, InterfaceID.Bankmain.BANKTAGS_HEADERS);
        harness.controller.onMenuOptionClicked(menuClick(bankTagsHeaderChild.asWidget(), "Collapse", 0, 0));
        assertFalse(harness.controller.isTabActive());
    }

    @Test
    void onScriptPostFired_fullBankBuildSequenceWithSearching_keepsTabActiveFiltersAndUpdatesTitle() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        FakeWidget titleWidget = harness.client.putWidget(
                InterfaceID.Bankmain.TITLE,
                new FakeWidget(InterfaceID.Bankmain.TITLE));
        activateTab(harness, universe);

        harness.controller.onScriptPostFired(new ScriptPostFired(ScriptID.BANKMAIN_BUILD));
        harness.controller.onScriptPostFired(new ScriptPostFired(ScriptID.BANKMAIN_SEARCHING));

        assertTrue(harness.controller.isTabActive());

        int[] tagTabStack = {0};
        harness.client.setIntStack(tagTabStack, 1);
        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.SEARCHING_TAG_TAB_CALLBACK));
        assertEquals(1, tagTabStack[0]);

        int[] matchingStack = {-1, ItemID.COINS};
        harness.client.setIntStack(matchingStack, 2);
        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK));
        assertEquals(1, matchingStack[0]);

        int[] nonMatchingStack = {-1, ItemID.SHARK};
        harness.client.setIntStack(nonMatchingStack, 2);
        harness.controller.onScriptCallbackEvent(callbackEvent(AutopilotBankTabController.BANK_SEARCH_FILTER_CALLBACK));
        assertEquals(0, nonMatchingStack[0]);

        harness.controller.onScriptPostFired(new ScriptPostFired(ScriptID.BANKMAIN_FINISHBUILDING));

        assertTrue(harness.controller.isTabActive());
        assertEquals("Ironman Autopilot: Task prep-task", titleWidget.text());
    }

    @Test
    void onScriptPostFired_bankMainSearchToggle_deactivatesActiveTab() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        activateTab(harness, universe);

        harness.controller.onScriptPostFired(new ScriptPostFired(ScriptID.BANKMAIN_SEARCH_TOGGLE));

        assertFalse(harness.controller.isTabActive());
    }

    @Test
    void shouldPulseAndOnGameTick_prepPhaseWithBankableItems_pulsesButtonSpriteUntilActivatedOrSatisfied() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        FakeWidget borderWidget = universe.children().get(0);
        FakeWidget toggleWidget = universe.children().get(1);

        assertTrue(harness.controller.shouldPulse());
        int initialSprite = borderWidget.spriteId();

        harness.controller.onGameTick();
        harness.controller.onGameTick();
        int pulsedSprite = borderWidget.spriteId();
        assertNotEquals(initialSprite, pulsedSprite);

        harness.controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));
        assertFalse(harness.controller.shouldPulse());
        int activeSprite = borderWidget.spriteId();

        harness.controller.onGameTick();
        harness.controller.onGameTick();
        assertEquals(activeSprite, borderWidget.spriteId());

        harness.controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));
        harness.fixture.updateInventory(Map.of(ItemID.COINS, 100, ItemID.AMULET_OF_GLORY_4, 1));
        harness.controller.onStateChanged();

        assertFalse(harness.controller.shouldPulse());
    }

    @Test
    void onGameTick_pulseTransitionsToIdleWithoutToggling_resetsButtonSpriteAndStopsPulsing() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        FakeWidget borderWidget = universe.children().get(0);

        assertTrue(harness.controller.shouldPulse());
        harness.controller.onGameTick();
        int highlightedSprite = borderWidget.spriteId();

        harness.fixture.updateInventory(Map.of(ItemID.COINS, 100, ItemID.AMULET_OF_GLORY_4, 1));
        assertFalse(harness.controller.shouldPulse());

        harness.controller.onGameTick();
        int idleSprite = borderWidget.spriteId();
        assertNotEquals(highlightedSprite, idleSprite);

        harness.controller.onGameTick();
        assertEquals(idleSprite, borderWidget.spriteId());
    }

    @Test
    void shouldEnableTab_configDisabledPausedLoggedOutOrYielded_suppressesTab() {
        Harness prepHarness = createPrepHarness();
        assertTrue(prepHarness.controller.shouldEnableTab());

        prepHarness.config.setShowBankFilterTab(false);
        assertFalse(prepHarness.controller.shouldEnableTab());
        prepHarness.config.setShowBankFilterTab(true);

        prepHarness.fixture.session.setGuidancePaused(true);
        assertFalse(prepHarness.controller.shouldEnableTab());
        prepHarness.fixture.session.setGuidancePaused(false);

        prepHarness.fixture.session.onLoggedOut();
        assertFalse(prepHarness.controller.shouldEnableTab());

        TaskDefinition questTask = task("quest-handoff")
                .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 50, "Coins")))
                .steps(List.of(
                        StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
                                .quest(Quest.WATERFALL_QUEST)
                                .build()))
                .build();
        BankTabSessionFixture questFixture = new BankTabSessionFixture(
                questTask,
                Map.of(),
                Map.of(),
                Map.of(Quest.WATERFALL_QUEST, QuestState.IN_PROGRESS));
        questFixture.publishInitialSnapshot();
        AutopilotBankTabController questController = new AutopilotBankTabController(
                new FakeBankClient().asClient(),
                new ToggleableConfig(),
                questFixture.session,
                IntUnaryOperator.identity(),
                () -> { });

        assertFalse(questController.shouldEnableTab());
        assertFalse(questController.shouldPulse());
    }

    @Test
    void cleanup_widgetClosedConfigDisablePauseAndShutDown_deactivatesAndHidesSyntheticWidgets() {
        Harness closedHarness = createPrepHarness();
        FakeWidget closedUniverse = closedHarness.openBank();
        activateTab(closedHarness, closedUniverse);

        closedHarness.controller.onWidgetClosed(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));

        assertFalse(closedHarness.controller.isTabActive());
        assertWidgetsCleanedUp(closedUniverse);

        Harness configHarness = createPrepHarness();
        FakeWidget configUniverse = configHarness.openBank();
        activateTab(configHarness, configUniverse);
        configHarness.config.setShowBankFilterTab(false);

        configHarness.controller.onStateChanged();

        assertFalse(configHarness.controller.isTabActive());
        assertEquals(1, configHarness.resetSearchCount.get());
        assertEquals(1, configHarness.layoutCount.get());
        assertWidgetsCleanedUp(configUniverse);

        Harness pauseHarness = createPrepHarness();
        FakeWidget pauseUniverse = pauseHarness.openBank();
        activateTab(pauseHarness, pauseUniverse);
        pauseHarness.fixture.session.setGuidancePaused(true);

        pauseHarness.controller.onStateChanged();

        assertFalse(pauseHarness.controller.isTabActive());
        assertEquals(1, pauseHarness.resetSearchCount.get());
        assertEquals(1, pauseHarness.layoutCount.get());
        assertWidgetsCleanedUp(pauseUniverse);

        Harness shutdownHarness = createPrepHarness();
        FakeWidget shutdownUniverse = shutdownHarness.openBank();
        activateTab(shutdownHarness, shutdownUniverse);

        shutdownHarness.controller.shutDown();

        assertFalse(shutdownHarness.controller.isTabActive());
        assertTrue(shutdownHarness.controller.getCurrentPlan().isEmpty());
        assertEquals(1, shutdownHarness.resetSearchCount.get());
        assertEquals(1, shutdownHarness.layoutCount.get());
        assertWidgetsCleanedUp(shutdownUniverse);
    }

    @Test
    void shutDown_whenBankClosed_doesNotRelayoutOrResetBank() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        activateTab(harness, universe);
        universe.withHidden(true);

        harness.controller.shutDown();

        assertFalse(harness.controller.isTabActive());
        assertTrue(harness.controller.getCurrentPlan().isEmpty());
        assertEquals(1, harness.resetSearchCount.get());
        assertEquals(0, harness.layoutCount.get());
    }

    @Test
    void onStateChanged_activeTabRemainsEligibleWhileBankOpen_recomputesPlanAndRelayoutsBank() {
        Harness harness = createPrepHarness();
        FakeWidget universe = harness.openBank();
        activateTab(harness, universe);
        harness.fixture.updateInventory(Map.of(ItemID.COINS, 100));

        harness.controller.onStateChanged();

        assertTrue(harness.controller.isTabActive());
        assertEquals(1, harness.resetSearchCount.get());
        assertEquals(1, harness.layoutCount.get());
        BankTabItemPlan updatedPlan = harness.controller.getCurrentPlan().orElseThrow();
        assertEquals(1, updatedPlan.getCarriedItems().size());
        assertEquals(ItemID.COINS, updatedPlan.getCarriedItems().get(0).getItemId());
    }

    private static void activateTab(Harness harness, FakeWidget universe) {
        FakeWidget toggleWidget = universe.children().get(1);
        harness.controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));
        assertTrue(harness.controller.isTabActive());
    }

    private static void assertWidgetsCleanedUp(FakeWidget universe) {
        FakeWidget borderWidget = universe.children().get(0);
        FakeWidget toggleWidget = universe.children().get(1);
        assertTrue(borderWidget.isHidden());
        assertTrue(toggleWidget.isHidden());
        assertNull(toggleWidget.actionAt(0));
        assertFalse(toggleWidget.hasListener());
        assertNull(toggleWidget.onOpListener());
    }

    private static ScriptCallbackEvent callbackEvent(String eventName) {
        ScriptCallbackEvent event = new ScriptCallbackEvent();
        event.setEventName(eventName);
        return event;
    }

    private static Harness createPrepHarness() {
        return createPrepHarness(IntUnaryOperator.identity());
    }

    private static Harness createPrepHarness(IntUnaryOperator canonicalizer) {
        TaskDefinition prepTask = task("prep-task")
                .recommendedItems(List.of(
                        new ItemRequirement(ItemID.COINS, 100, "Coins"),
                        new ItemRequirement(ItemID.AMULET_OF_GLORY_4, 1, "Amulet of glory")))
                .steps(List.of(
                        StepDefinition.builder(StepType.NOTE, "Withdraw supplies").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(prepTask);
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.COINS, 500, ItemID.AMULET_OF_GLORY_4, 1));

        FakeBankClient client = new FakeBankClient();
        ToggleableConfig config = new ToggleableConfig();
        AtomicInteger layoutCount = new AtomicInteger();
        AtomicInteger resetSearchCount = new AtomicInteger();
        AutopilotBankTabController controller = new AutopilotBankTabController(
                client.asClient(),
                config,
                fixture.session,
                canonicalizer,
                layoutCount::incrementAndGet,
                resetSearchCount::incrementAndGet);
        return new Harness(fixture, client, config, layoutCount, resetSearchCount, controller);
    }

    private static final class Harness {
        private final BankTabSessionFixture fixture;
        private final FakeBankClient client;
        private final ToggleableConfig config;
        private final AtomicInteger layoutCount;
        private final AtomicInteger resetSearchCount;
        private final AutopilotBankTabController controller;

        private Harness(
                BankTabSessionFixture fixture,
                FakeBankClient client,
                ToggleableConfig config,
                AtomicInteger layoutCount,
                AtomicInteger resetSearchCount,
                AutopilotBankTabController controller) {
            this.fixture = fixture;
            this.client = client;
            this.config = config;
            this.layoutCount = layoutCount;
            this.resetSearchCount = resetSearchCount;
            this.controller = controller;
        }

        private FakeWidget openBank() {
            FakeWidget universe = client.putWidget(
                    InterfaceID.Bankmain.UNIVERSE,
                    new FakeWidget(InterfaceID.Bankmain.UNIVERSE).withBounds(BANK_BOUNDS));
            WidgetLoaded loaded = new WidgetLoaded();
            loaded.setGroupId(InterfaceID.BANKMAIN);
            controller.onWidgetLoaded(loaded);
            return universe;
        }
    }
}
