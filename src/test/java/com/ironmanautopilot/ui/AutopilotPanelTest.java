package com.ironmanautopilot.ui;

import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.testsupport.SwingTestComponents.button;
import static com.ironmanautopilot.testsupport.SwingTestComponents.find;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasLabel;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.LookAndFeel;
import javax.swing.JMenuItem;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.jupiter.api.Test;

final class AutopilotPanelTest {
    private static final String MAIN_ROUTE = "main";
    private static final String OTHER_ROUTE = "other";
    private static final String QUICK_TASK = "coins";
    private static final String AFK_TASK = "afk";
    private static final String ALMOST_TASK = "almost";
    private static final String QUEST_TASK = "quest";

    private final GuideCatalog catalog = catalog();
    private final RequirementEvaluator evaluator = new RequirementEvaluator(catalog);
    private final AutopilotEngine engine = new AutopilotEngine(catalog, evaluator);
    private final AutopilotPanelActions actions = mock(AutopilotPanelActions.class);

    @Test
    void updateState_loggedOut_replacesBothTabsWithOfflineCard() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            assertTrue(GraphicsEnvironment.isHeadless());

            panel.showSuggestionsTab();

            assertTrue(hasLabel(panel, "Offline"));
            assertTrue(hasLabel(panel, "Log in to Old School RuneScape"));
            assertFalse(hasButton(panel, "Quick"));
        });
    }

    @Test
    void updateState_bankSyncChanges_updatesTheWarningAndShowsTheActiveSteps() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            assertTrue(hasLabel(panel, "Task coins"));
            assertTrue(hasLabel(panel, "Collect coins"));
            assertTrue(hasLabel(panel, "Talk to the guide"));
            assertTrue(hasLabel(panel, "Open bank once to sync"));

            panel.updateState(view(MAIN_ROUTE, account().lastBankSyncEpochMs(1).build()));

            assertFalse(hasLabel(panel, "Open bank once to sync"));
        });
    }

    @Test
    void clickSkip_activeTask_preservesUndoAcrossSnapshotAndRestoresTask() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));

            click(panel, "Skip");
            panel.updateState(view(MAIN_ROUTE, account().skippedTaskIds(Set.of(QUICK_TASK)).build()));
            assertTrue(hasLabel(panel, "Skipped Task coins"));
            click(panel, "Undo");

            verify(actions).skipTask(QUICK_TASK);
            verify(actions).unskipTask(QUICK_TASK);
            assertFalse(hasButton(panel, "Undo"));
        });
    }

    @Test
    void clickComplete_lastStep_handsOffToQuestHelperAndOffersUndo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            UiSpriteProvider sprites = sprites();
            AutopilotPanel panel = panel(sprites);
            panel.updateState(view(OTHER_ROUTE, account().build()));
            assertTrue(hasLabel(panel, "Follow in Quest Helper"));
            verify(sprites).applyQuestIcon(any(JLabel.class));

            click(panel, "Complete");
            assertTrue(hasLabel(panel, "Completed Task quest"));
            click(panel, "Undo");

            verify(actions).completeTask(QUEST_TASK);
            verify(actions).unmarkTaskCompleted(QUEST_TASK);
            assertFalse(hasButton(panel, "Undo"));
        });
    }

    @Test
    void updateState_metPrerequisites_collapsesUntilDisclosureIsClicked() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            assertFalse(hasLabel(panel, "Thieving 5"));

            click(panel, "1/1 prerequisites met");

            assertTrue(hasLabel(panel, "Thieving 5"));
        });
    }

    @Test
    void updateState_requiredItems_autoExpandsMissingAndRetainsManualExpansion() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            UiSpriteProvider sprites = sprites();
            AutopilotPanel panel = panel(sprites);
            panel.updateState(view(MAIN_ROUTE, account().build()));
            assertTrue(hasLabel(panel, "0/500 (sync bank)"));
            assertFalse(hasButton(panel, "All items ready (1/1)"));

            AccountState owned = account().inventoryItems(Map.of(ItemID.COINS, 500)).build();
            panel.updateState(view(MAIN_ROUTE, owned));
            assertFalse(hasLabel(panel, "500/500"));
            click(panel, "All items ready (1/1)");
            panel.updateState(view(MAIN_ROUTE, account().lastBankSyncEpochMs(1)
                .inventoryItems(Map.of(ItemID.COINS, 510)).build()));

            assertTrue(hasLabel(panel, "510/500"));
            verify(sprites, atLeastOnce()).applyItemIcon(any(JLabel.class), eq(ItemID.COINS), eq(500));
        });
    }

    @Test
    void clickSteps_moreThanFourSteps_togglesOnlyTheStepList() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));

            click(panel, "Steps");
            assertFalse(hasLabel(panel, "Talk to the guide"));
            assertTrue(hasButton(panel, "Next step"));
            click(panel, "Steps");

            assertTrue(hasLabel(panel, "Talk to the guide"));
        });
    }

    @Test
    void updateState_currentSkillStep_showsProgressAndRewind() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            UiSpriteProvider sprites = sprites();
            AutopilotPanel panel = panel(sprites);
            panel.updateState(view(AutopilotRequest.builder(MAIN_ROUTE, account().build())
                .stepCursor(Optional.of(new TaskStepCursor(QUICK_TASK, 1)))
                .build()));
            assertTrue(hasLabel(panel, "Thieving"));
            assertTrue(hasLabel(panel, "5 / 20"));
            verify(sprites).getSkillIcon(Skill.THIEVING);

            find(panel, AbstractButton.class, button -> "Rewind steps".equals(button.getToolTipText()))
                .orElseThrow().doClick(0);

            verify(actions).rewindSteps();
        });
    }

    @Test
    void updateState_logoutAfterSkip_clearsUndoBanner() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            click(panel, "Skip");
            assertTrue(hasButton(panel, "Undo"));

            panel.updateState(new SessionViewSnapshot(false, Optional.empty(), account().build()));

            assertFalse(hasButton(panel, "Undo"));
            assertTrue(hasLabel(panel, "Offline"));
        });
    }

    @Test
    void clickFilters_moodAndDrawerFilters_clearRestoresAllDefaultsAtSidebarWidth() throws Exception {
        withRuneLiteLookAndFeel(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            click(panel, "Suggestions");
            assertTrue(hasLabel(panel, "3 ready"));
            assertFalse(hasLabel(panel, "Duration"));

            click(panel, "Quick");
            assertTrue(hasLabel(panel, "Task coins"));
            assertFalse(hasLabel(panel, "Task afk"));
            click(panel, "Filters");
            combo(panel, "Category").setSelectedIndex(2);
            combo(panel, "Duration").setSelectedIndex(1);
            click(panel, "Almost ready (1 away)");

            assertTrue(hasLabel(panel, "No tasks match these filters."));
            assertFitsMoodBar(panel);
            click(panel, "Clear filters");

            assertEquals("All types", combo(panel, "Category").getSelectedItem().toString());
            assertEquals("Any time", combo(panel, "Duration").getSelectedItem().toString());
            assertTrue(button(panel, "Almost ready (1 away)").isSelected());
            assertFalse(button(panel, "Quick").isSelected());
            assertTrue(hasLabel(panel, "Task afk"));
            verify(actions).setIncludeAlmostReady(false);
            verify(actions).setIncludeAlmostReady(true);
        });
    }

    @Test
    void clickStartTask_readySuggestion_focusesAndReturnsToAutopilot() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            panel.showSuggestionsTab();
            click(panel, "Quick");

            click(panel, "Start task");

            verify(actions).focusTask(QUICK_TASK);
            assertEquals(AutopilotPanel.Tab.AUTOPILOT, panel.getSelectedTab());
        });
    }

    @Test
    void clickPinTask_almostReadySuggestion_formatsMissingRequirementAndFocusesTask() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            panel.showSuggestionsTab();
            assertTrue(hasLabel(panel, "1 AWAY"));
            assertTrue(hasLabel(panel, "Thieving 10 (now 5)"));

            click(panel, "Pin task");

            verify(actions).focusTask(ALMOST_TASK);
            assertEquals(AutopilotPanel.Tab.AUTOPILOT, panel.getSelectedTab());
        });
    }

    @Test
    void clickReturn_focusedSnapshot_clearsFocus() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            AccountState state = account().build();
            panel.updateState(view(AutopilotRequest.builder(MAIN_ROUTE, state).focusedTaskId(AFK_TASK).build()));
            assertTrue(hasLabel(panel, "Pinned from Suggestions"));
            assertTrue(hasLabel(panel, "Focus"));

            click(panel, "Return");

            verify(actions).clearFocusedTask();
        });
    }

    @Test
    void selectRoute_syncAndUserSelection_dispatchesOnlyTheUserChange() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(OTHER_ROUTE, account().build()));
            JComboBox<?> selector = combo(panel, "Active route");
            assertEquals("Quest route", selector.getSelectedItem().toString());
            panel.updateState(view(MAIN_ROUTE, account().build()));
            assertEquals("Early route", selector.getSelectedItem().toString());
            verifyNoInteractions(actions);

            selector.setSelectedIndex(1);

            verify(actions).selectRoute(OTHER_ROUTE);
        });
    }

    @Test
    void clickChapter_pendingTask_offersContextActionsWithUndo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            assertTrue(find(panel, JLabel.class, label -> "Task almost".equals(label.getText())).isEmpty());
            find(panel, AbstractButton.class, button ->
                "Starter chapter".equals(button.getAccessibleContext().getAccessibleName()))
                .orElseThrow().doClick(0);

            JLabel task = find(panel, JLabel.class, label -> "Task almost".equals(label.getText())).orElseThrow();
            JComponent row = (JComponent) task.getParent();
            JMenuItem complete = Arrays.stream(row.getComponentPopupMenu().getComponents())
                .filter(JMenuItem.class::isInstance)
                .map(JMenuItem.class::cast)
                .filter(item -> "Mark complete".equals(item.getText()))
                .findFirst()
                .orElseThrow();
            complete.doClick(0);

            verify(actions).completeTask(ALMOST_TASK);
            assertTrue(hasLabel(panel, "Completed Task almost"));
        });
    }

    @Test
    void clickBrowseSuggestions_completedRoute_opensSuggestions() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(OTHER_ROUTE, account().manualCompletedTaskIds(Set.of(QUEST_TASK)).build()));
            assertTrue(hasLabel(panel, "Route complete!"));

            click(panel, "Browse Suggestions");

            assertEquals(AutopilotPanel.Tab.SUGGESTIONS, panel.getSelectedTab());
        });
    }

    private static void assertFitsMoodBar(AutopilotPanel panel) {
        panel.setSize(PluginPanel.PANEL_WIDTH, 150);
        layout(panel);
        JScrollPane scroll = panel.getScrollPane();
        assertFalse(scroll.getHorizontalScrollBar().isVisible());
        assertTrue(scroll.getVerticalScrollBar().isVisible());
        assertEquals(213, scroll.getViewport().getWidth(),
            "scroll pane " + scroll.getBounds() + ", border " + scroll.getInsets()
                + ", vertical bar " + scroll.getVerticalScrollBar().getBounds()
                + ", panel " + panel.getBounds() + ", panel border " + panel.getInsets());

        AbstractButton filters = button(panel, "Filters (3)");
        assertEquals(filters.getPreferredSize().width, filters.getWidth());
        for (Component chip : filters.getParent().getComponents()) {
            assertTrue(chip.getX() >= 0 && chip.getX() + chip.getWidth() <= chip.getParent().getWidth(),
                chip.getBounds() + " outside " + chip.getParent().getBounds()
                    + " with viewport " + scroll.getViewport().getBounds());
            if (chip instanceof AbstractButton) {
                assertTrue(chip.getWidth() >= chip.getPreferredSize().width, ((AbstractButton) chip).getText());
            }
        }
    }

    private static void withRuneLiteLookAndFeel(Runnable test) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel previous = UIManager.getLookAndFeel();
            setLookAndFeel(new RuneLiteLAF());
            try {
                test.run();
            } finally {
                setLookAndFeel(previous);
            }
        });
    }

    private static void setLookAndFeel(LookAndFeel lookAndFeel) {
        try {
            UIManager.setLookAndFeel(lookAndFeel);
        } catch (UnsupportedLookAndFeelException exception) {
            throw new AssertionError(exception);
        }
    }

    private static void layout(Container container) {
        container.doLayout();
        for (Component component : container.getComponents()) {
            if (component instanceof Container) {
                layout((Container) component);
            }
        }
    }

    private AutopilotPanel panel() {
        return panel(sprites());
    }

    private AutopilotPanel panel(UiSpriteProvider sprites) {
        return new AutopilotPanel(catalog, new SuggestionEngine(catalog, evaluator),
            new AutopilotPanel.Controls(sprites, actions));
    }

    private static UiSpriteProvider sprites() {
        UiSpriteProvider sprites = mock(UiSpriteProvider.class);
        when(sprites.getPluginIcon()).thenReturn(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB));
        return sprites;
    }

    private SessionViewSnapshot view(String routeId, AccountState state) {
        return view(AutopilotRequest.builder(routeId, state).build());
    }

    private SessionViewSnapshot view(AutopilotRequest request) {
        return new SessionViewSnapshot(true, Optional.of(engine.evaluate(request)), request.getAccountState());
    }

    private static AccountState.Builder account() {
        return AccountState.builder().skillLevels(Map.of(Skill.THIEVING, 5));
    }

    private static GuideCatalog catalog() {
        TaskDefinition coins = task(QUICK_TASK, TaskCategory.GATHER)
            .tags(Set.of(TaskTag.QUICK_WIN))
            .estimatedMinutes(10)
            .prerequisites(new SkillRequirement(Skill.THIEVING, 5))
            .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 500, "Coins")))
            .steps(List.of(
                note("Collect coins"),
                StepDefinition.builder(StepType.SKILL_UNTIL, "Train Thieving")
                    .skill(Skill.THIEVING).targetLevel(20).build(),
                note("Talk to the guide"),
                note("Find the bank"),
                note("Count the coins"),
                note("Finish the task")))
            .build();
        TaskDefinition afk = task(AFK_TASK, TaskCategory.SKILL).tags(Set.of(TaskTag.AFK)).build();
        TaskDefinition almost = task(ALMOST_TASK, TaskCategory.SKILL)
            .prerequisites(new SkillRequirement(Skill.THIEVING, 10))
            .build();
        TaskDefinition quest = task(QUEST_TASK, TaskCategory.QUEST)
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
                .quest(Quest.WATERFALL_QUEST).build()))
            .build();
        RouteDefinition first = RouteDefinition.builder(MAIN_ROUTE, "Early route", "Test data")
            .chapters(List.of(new ChapterDefinition("starter", "Starter chapter", List.of(QUICK_TASK, ALMOST_TASK))))
            .build();
        RouteDefinition second = RouteDefinition.builder(OTHER_ROUTE, "Quest route", "Test data")
            .chapters(List.of(new ChapterDefinition("questing", "Questing", List.of(QUEST_TASK))))
            .build();

        return GuideCatalog.of(List.of(coins, afk, almost, quest), List.of(first, second));
    }

    private static StepDefinition note(String description) {
        return StepDefinition.builder(StepType.NOTE, description).build();
    }

    private static JComboBox<?> combo(AutopilotPanel panel, String name) {
        return find(panel, JComboBox.class, combo -> name.equals(combo.getAccessibleContext().getAccessibleName()))
            .orElseThrow();
    }

    private static boolean hasButton(AutopilotPanel panel, String text) {
        return find(panel, AbstractButton.class, button -> text.equals(button.getText())).isPresent();
    }

    private static void click(AutopilotPanel panel, String text) {
        button(panel, text).doClick(0);
    }
}
