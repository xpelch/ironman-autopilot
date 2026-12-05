package com.ironmanautopilot.ui;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.testsupport.SwingTestComponents.button;
import static com.ironmanautopilot.testsupport.SwingTestComponents.find;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasButtonName;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasLabel;
import static com.ironmanautopilot.testsupport.SwingTestComponents.suggestionCard;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.GsonBuilder;
import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.data.GuideRepository;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.ui.theme.OsrsTheme;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.LookAndFeel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

final class AutopilotPanelTest {
    private static final String MAIN_ROUTE = "main";
    private static final String OTHER_ROUTE = "other";
    private static final String CHAPTER_TITLE = "Chapter 1: Early Game Foundation and Long Wrapped Header";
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
    void constructor_usesOneScrollPaneWithHeaderAndTabsOutside() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = suggestionsPanel();
            JScrollPane scroll = panel.getScrollPane();

            assertSame(panel, panel.getWrappedPanel());
            assertFalse(SwingUtilities.isDescendingFrom(button(panel, "Suggestions"), scroll));
            assertFalse(SwingUtilities.isDescendingFrom(button(panel, "Autopilot"), scroll));
            JLabel title = find(panel, JLabel.class, label -> "Ironman Autopilot".equals(label.getText()))
                .orElseThrow();
            assertFalse(SwingUtilities.isDescendingFrom(title, scroll));
            assertTrue(SwingUtilities.isDescendingFrom(button(panel, "Quick"), scroll));
        });
    }

    @Test
    void updateState_loginOnSuggestions_showsSyncingUntilRealAccountArrives() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.showSuggestionsTab();
            panel.updateState(new SessionViewSnapshot(SessionPhase.SYNCING, Optional.empty(), account().build()));

            assertTrue(hasLabel(panel, "Syncing account..."));
            assertTrue(find(panel, JLabel.class, label -> "Syncing".equals(label.getText())).isPresent());
            assertFalse(hasButton(panel, "Start task"));
            assertFalse(hasButton(panel, "Pin task"));
            assertFalse(hasLabel(panel, "Open bank once to sync"));

            panel.updateState(view(MAIN_ROUTE, account().manualCompletedTaskIds(Set.of(QUICK_TASK)).build()));

            assertFalse(hasLabel(panel, "Syncing"));
            assertFalse(hasLabel(panel, "Task coins"));
            assertTrue(hasLabel(panel, "Task afk"));
            assertTrue(hasLabel(panel, "2 ready"));
            assertTrue(hasLabel(panel, "Open bank once to sync"));
        });
    }

    @Test
    void updateState_bankSyncChanges_updatesTheWarningAndShowsTheActiveSteps() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            assertTrue(hasLabel(panel, "Task coins"));
            assertTrue(hasLabel(panel, "0 / 2"));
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
    void updateState_differentTask_resetsPrerequisiteAndItemDisclosures() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            AccountState owned = account().inventoryItems(Map.of(ItemID.COINS, 500)).build();
            panel.updateState(view(MAIN_ROUTE, owned));
            click(panel, "1/1 prerequisites met");
            click(panel, "All items ready (1/1)");
            assertTrue(hasLabel(panel, "Thieving 5"));
            assertTrue(hasLabel(panel, "500/500"));

            panel.updateState(view(AutopilotRequest.builder(MAIN_ROUTE, owned).focusedTaskId(QUEST_TASK).build()));

            assertTrue(hasLabel(panel, "Task quest"));
            assertTrue(hasButton(panel, "1/1 prerequisites met"));
            assertTrue(hasButton(panel, "All items ready (1/1)"));
            assertFalse(hasLabel(panel, "Thieving 5"));
            assertFalse(hasLabel(panel, "500/500"));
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

            verify(actions).rewindSteps(QUICK_TASK);
        });
    }

    @Test
    void clickNextStep_activeCard_dispatchesDisplayedTaskAndStep() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(AutopilotRequest.builder(MAIN_ROUTE, account().build())
                .stepCursor(Optional.of(new TaskStepCursor(QUICK_TASK, 1))).build()));

            click(panel, "Next step");

            verify(actions).advanceStep(QUICK_TASK, 1);
        });
    }

    @ParameterizedTest
    @CsvSource({"0, true, false", "1, false, false", "2, false, true"})
    void updateState_focusedRepeatableTask_waitsForInGameCompletion(
        int cursor, boolean canAdvance, boolean waiting) throws Exception {
        TaskDefinition repeatable = task("zaff", TaskCategory.SHOP)
            .repeatable(true)
            .completion(new VarbitRequirement(VarbitID.ZAFF_LAST_CLAIMED, 1))
            .steps(List.of(note("Bring coins"), note("Buy the stock")))
            .build();
        GuideCatalog catalog = GuideCatalog.of(List.of(repeatable), List.of(route(MAIN_ROUTE, repeatable.getId())));
        RequirementEvaluator evaluator = new RequirementEvaluator(catalog);
        AccountState state = account().build();
        AutopilotRequest request = AutopilotRequest.builder(MAIN_ROUTE, state)
            .focusedTaskId(repeatable.getId())
            .stepCursor(Optional.of(new TaskStepCursor(repeatable.getId(), cursor)))
            .build();
        SessionViewSnapshot view = new SessionViewSnapshot(SessionPhase.SYNCED,
            Optional.of(new AutopilotEngine(catalog, evaluator).evaluate(request)), state);

        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = new AutopilotPanel(catalog, new SuggestionEngine(catalog, evaluator),
                new AutopilotPanel.Controls(sprites(), actions));
            panel.updateState(view);

            assertTrue(hasLabel(panel, repeatable.getTitle()));
            assertEquals(canAdvance, hasButton(panel, "Next step"));
            assertFalse(hasButton(panel, "Done"));
            assertFalse(hasButton(panel, "Complete"));
            assertEquals(waiting, hasLabel(panel, "Waiting for in-game completion."));
        });
    }

    @Test
    void updateState_logoutAfterSkip_clearsUndoBanner() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            click(panel, "Skip");
            assertTrue(hasButton(panel, "Undo"));

            panel.updateState(new SessionViewSnapshot(SessionPhase.OFFLINE, Optional.empty(), account().build()));

            assertFalse(hasButton(panel, "Undo"));
            assertTrue(hasLabel(panel, "Offline"));
        });
    }

    @Test
    void updateState_routeChangeAfterSkip_clearsUndoBanner() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, account().build()));
            click(panel, "Skip");
            assertTrue(hasButton(panel, "Undo"));

            panel.updateState(view(OTHER_ROUTE, account().build()));

            assertFalse(hasButton(panel, "Undo"));
            assertTrue(hasLabel(panel, "Task quest"));
        });
    }

    @Test
    void updateState_logoutThenSameRouteAndTask_resetsChapterAndCardDisclosures() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            SessionViewSnapshot synced = view(MAIN_ROUTE, account().build());
            panel.updateState(synced);
            click(panel, CHAPTER_TITLE);
            click(panel, "1/1 prerequisites met");
            assertTrue(find(panel, JLabel.class, label -> "Task almost".equals(label.getText())).isPresent());
            assertTrue(hasLabel(panel, "Thieving 5"));

            panel.updateState(new SessionViewSnapshot(SessionPhase.OFFLINE, Optional.empty(), account().build()));
            panel.updateState(synced);

            assertTrue(hasLabel(panel, "Task coins"));
            assertTrue(hasButton(panel, "1/1 prerequisites met"));
            assertTrue(find(panel, JLabel.class, label -> "Task almost".equals(label.getText())).isEmpty());
            assertFalse(hasLabel(panel, "Thieving 5"));
        });
    }

    @Test
    void clickQuick_defaultSuggestions_showsOnlyQuickTasks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = suggestionsPanel();
            assertTrue(hasLabel(panel, "3 ready"));
            assertFalse(hasLabel(panel, "Duration"));

            click(panel, "Quick");

            assertTrue(hasLabel(panel, "Task coins"));
            assertFalse(hasLabel(panel, "Task afk"));
        });
    }

    @Test
    void selectCategory_noMatchingTasks_showsFilteredEmptyMessage() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = suggestionsPanel();
            click(panel, "Filters");

            combo(panel, "Category").setSelectedIndex(TaskCategory.SHOP.ordinal() + 1);

            assertTrue(hasLabel(panel, "No tasks match these filters."));
            assertFalse(hasLabel(panel, "All tasks completed!"));
            assertTrue(hasButton(panel, "Clear filters"));
        });
    }

    @Test
    void updateState_emptyResults_prioritizesCompletedCatalogWithActiveFilter() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = suggestionsPanel();
            AccountState blocked = account().skillLevels(Map.of(Skill.THIEVING, 5))
                .manualCompletedTaskIds(Set.of(QUICK_TASK, AFK_TASK, QUEST_TASK)).build();
            panel.updateState(view(MAIN_ROUTE, blocked));
            assertTrue(hasLabel(panel, "No eligible suggestions"));
            assertFalse(hasLabel(panel, "All tasks completed!"));
            assertFalse(hasButton(panel, "Clear filters"));

            click(panel, "Quick");
            assertTrue(hasButton(panel, "Clear filters"));

            AccountState completed = account()
                .manualCompletedTaskIds(Set.of(QUICK_TASK, AFK_TASK, QUEST_TASK, ALMOST_TASK)).build();
            panel.updateState(view(MAIN_ROUTE, completed));

            assertTrue(hasLabel(panel, "All tasks completed!"));
            assertFalse(hasLabel(panel, "No eligible suggestions"));
            assertFalse(hasButton(panel, "Clear filters"));
        });
    }

    @Test
    void selectDuration_shortLimit_showsOnlyShortTasks() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = suggestionsPanel();
            click(panel, "Filters");

            combo(panel, "Duration").setSelectedIndex(1);

            assertTrue(hasLabel(panel, "Task coins"));
            assertFalse(hasLabel(panel, "Task afk"));
        });
    }

    @Test
    void clickAlmostReady_enabledPreference_hidesAlmostReadyCardsAndPersistsSetting() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = suggestionsPanel();
            click(panel, "Filters");
            assertTrue(hasLabel(panel, "Task almost"));

            click(panel, "Almost ready (1 away)");

            assertFalse(hasLabel(panel, "Task almost"));
            verify(actions).setIncludeAlmostReady(false);
        });
    }

    @Test
    void clickClearFilters_activeFilters_restoresAllDefaults() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = suggestionsPanel();
            selectFilters(panel);

            click(panel, "Clear filters");

            assertEquals("All types", combo(panel, "Category").getSelectedItem().toString());
            assertEquals("Any time", combo(panel, "Duration").getSelectedItem().toString());
            assertTrue(button(panel, "Almost ready (1 away)").isSelected());
            assertFalse(button(panel, "Quick").isSelected());
            assertTrue(hasLabel(panel, "Task afk"));
            verify(actions).setIncludeAlmostReady(true);
        });
    }

    @Test
    void layout_narrowSidebar_fitsAllMoodChipsInViewport() throws Exception {
        withRuneLiteLookAndFeel(() -> {
            AutopilotPanel panel = suggestionsPanel();
            selectFilters(panel);

            assertFitsMoodBar(panel);
        });
    }

    @Test
    void layoutAndPaint_enrichedQuestCard_wrapsNotesAndOpensWiki() throws Exception {
        String wikiUrl = "https://oldschool.runescape.wiki/w/Waterfall_Quest";
        TaskDefinition enriched = task(QUEST_TASK, TaskCategory.QUEST)
            .summary("Early experience rewards unlock additional training and quest requirements.")
            .wikiUrl(wikiUrl)
            .steps(List.of(
                StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
                    .quest(Quest.WATERFALL_QUEST).locationHint("West bank near the waterfall, beside the river crossing.")
                    .tips(List.of("Check supplies before following the reference guide.", "Bring coins for travel."))
                    .build(),
                StepDefinition.builder(StepType.NOTE, "Check rewards").tips(List.of("Future note")).build()))
            .build();
        GuideCatalog enrichedCatalog = GuideCatalog.of(List.of(enriched), List.of(route(OTHER_ROUTE, QUEST_TASK)));
        RequirementEvaluator enrichedEvaluator = new RequirementEvaluator(enrichedCatalog);
        AutopilotEngine enrichedEngine = new AutopilotEngine(enrichedCatalog, enrichedEvaluator);

        withRuneLiteLookAndFeel(() -> {
            AutopilotPanel panel = new AutopilotPanel(enrichedCatalog, new SuggestionEngine(enrichedCatalog, enrichedEvaluator),
                new AutopilotPanel.Controls(sprites(), actions));
            AccountState state = account().build();
            panel.updateState(new SessionViewSnapshot(SessionPhase.SYNCED,
                Optional.of(enrichedEngine.evaluate(AutopilotRequest.builder(OTHER_ROUTE, state).build())), state));

            assertTrue(hasLabel(panel, "Early experience"));
            JLabel location = find(panel, JLabel.class, label -> label.getText() != null && label.getText().contains("West bank"))
                .orElseThrow();
            assertEquals(OsrsTheme.OSRS_QUEST_BLUE, location.getForeground());
            assertTrue(hasLabel(panel, "Check supplies"));
            assertTrue(hasLabel(panel, "Bring coins"));
            assertFalse(hasLabel(panel, "Future note"));
            assertTrue(hasLabel(panel, "Head to the quest"));
            assertLayoutsAndPaints(panel);
            assertCardFits(panel);
            click(panel, "Wiki");
            verify(actions).openWiki(wikiUrl);
            verifyNoMoreInteractions(actions);

            AccountState inProgress = account().questStates(Map.of(Quest.WATERFALL_QUEST, QuestState.IN_PROGRESS)).build();
            panel.updateState(new SessionViewSnapshot(SessionPhase.SYNCED,
                Optional.of(enrichedEngine.evaluate(AutopilotRequest.builder(OTHER_ROUTE, inProgress).build())), inProgress));

            assertTrue(hasLabel(panel, "Follow in Quest Helper"));
            assertFalse(hasLabel(panel, "Head to the quest"));
            assertLayoutsAndPaints(panel);
            assertCardFits(panel);
        });
    }

    private static void assertCardFits(AutopilotPanel panel) {
        JScrollPane scroll = panel.getScrollPane();
        assertFalse(scroll.getHorizontalScrollBar().isVisible());
        ActiveTaskCard card = find(panel, ActiveTaskCard.class, component -> true).orElseThrow();
        Rectangle cardBounds = SwingUtilities.convertRectangle(card.getParent(), card.getBounds(), scroll.getViewport().getView());
        assertTrue(cardBounds.x >= 0 && cardBounds.x + cardBounds.width <= scroll.getViewport().getWidth());
        assertChildrenFit(card, card);
    }

    private static void assertChildrenFit(Container parent, ActiveTaskCard card) {
        for (Component child : parent.getComponents()) {
            Rectangle bounds = SwingUtilities.convertRectangle(parent, child.getBounds(), card);
            assertTrue(bounds.x >= 0 && bounds.x + bounds.width <= card.getWidth(), child + " outside card " + card.getWidth());
            if (child instanceof JLabel || child instanceof AbstractButton) {
                assertTrue(child.getWidth() >= child.getPreferredSize().width, child.toString());
            }
            if (child instanceof Container) {
                assertChildrenFit((Container) child, card);
            }
        }
    }

    @Test
    void layoutAndPaint_allViewsUnderRuneLiteLaf_completesWithPositiveSizes() throws Exception {
        withRuneLiteLookAndFeel(() -> {
            AutopilotPanel panel = panel();
            assertLayoutsAndPaints(panel);

            panel.updateState(new SessionViewSnapshot(SessionPhase.SYNCING, Optional.empty(), account().build()));
            assertLayoutsAndPaints(panel);

            AccountState owned = account().inventoryItems(Map.of(ItemID.COINS, 500)).build();
            panel.updateState(view(MAIN_ROUTE, owned));
            assertLayoutsAndPaints(panel);

            click(panel, CHAPTER_TITLE);
            click(panel, "1/1 prerequisites met");
            click(panel, "All items ready (1/1)");
            assertLayoutsAndPaints(panel);

            panel.updateState(view(OTHER_ROUTE, account().manualCompletedTaskIds(Set.of(QUEST_TASK)).build()));
            assertLayoutsAndPaints(panel);

            panel.showSuggestionsTab();
            click(panel, "Filters");
            assertLayoutsAndPaints(panel);
        });
    }

    @Test
    void layoutAndPaint_bundledRouteExpanded_fitsViewportAndScrollsToRaids() throws Exception {
        GuideCatalog bundled = GuideRepository.loadFromClasspath(new GsonBuilder().create());
        RouteDefinition route = bundled.findRoute("bruhsailer").orElseThrow();
        RequirementEvaluator bundledEvaluator = new RequirementEvaluator(bundled);
        AutopilotEngine bundledEngine = new AutopilotEngine(bundled, bundledEvaluator);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.HITPOINTS, 10)).build();

        withRuneLiteLookAndFeel(() -> {
            AutopilotPanel panel = new AutopilotPanel(bundled, new SuggestionEngine(bundled, bundledEvaluator),
                new AutopilotPanel.Controls(sprites(), actions));
            panel.updateState(new SessionViewSnapshot(SessionPhase.SYNCED,
                Optional.of(bundledEngine.evaluate(AutopilotRequest.builder(route.getId(), state).build())), state));
            route.getChapters().forEach(chapter -> click(panel, chapter.getTitle()));

            for (ChapterDefinition chapter : route.getChapters()) {
                Container renderedChapter = button(panel, chapter.getTitle()).getParent();
                long rows = Arrays.stream(renderedChapter.getComponents())
                    .filter(Component::isVisible)
                    .filter(JComponent.class::isInstance)
                    .map(JComponent.class::cast)
                    .filter(component -> component.getComponentPopupMenu() != null)
                    .count();
                assertEquals(chapter.getTaskIds().size(), rows, chapter.getTitle());
            }

            assertLayoutsAndPaints(panel);

            JScrollPane scroll = panel.getScrollPane();
            assertTrue(scroll.getVerticalScrollBar().isVisible());
            assertFalse(scroll.getHorizontalScrollBar().isVisible());
            assertEquals(scroll.getViewport().getExtentSize().width, scroll.getViewport().getView().getWidth());

            JLabel raids = find(panel, JLabel.class,
                label -> label.getText() != null && label.getText().contains("Build an endgame raid kit"))
                .orElseThrow();
            scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum());
            Rectangle raidsBounds = SwingUtilities.convertRectangle(raids.getParent(), raids.getBounds(),
                scroll.getViewport().getView());
            assertTrue(scroll.getViewport().getViewRect().contains(raidsBounds), raidsBounds::toString);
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
    void showSuggestionsTab_focusedTask_disablesActiveCardButton() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(AutopilotRequest.builder(MAIN_ROUTE, account().build())
                .focusedTaskId(AFK_TASK).build()));

            panel.showSuggestionsTab();

            assertFalse(button(suggestionCard(panel, "Task afk"), "Active").isEnabled());
        });
    }

    @Test
    void clickSkip_otherSuggestion_dispatchesItsTaskAndShowsMatchingUndo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(AutopilotRequest.builder(MAIN_ROUTE, account().build())
                .focusedTaskId(AFK_TASK).build()));
            panel.showSuggestionsTab();

            button(suggestionCard(panel, "Task almost"), "Skip").doClick(0);

            verify(actions).skipTask(ALMOST_TASK);
            assertTrue(hasLabel(panel, "Skipped Task almost"));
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

    @ParameterizedTest
    @MethodSource("chapterActions")
    void clickChapter_taskStatus_offersOnlyItsContextActions(
        AccountState state, List<String> expectedItems, String selectedItem,
        Consumer<AutopilotPanelActions> expectedAction) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AutopilotPanel panel = panel();
            panel.updateState(view(MAIN_ROUTE, state));
            assertTrue(find(panel, JLabel.class, label -> "Task almost".equals(label.getText())).isEmpty());
            click(panel, CHAPTER_TITLE);

            JLabel task = find(panel, JLabel.class, label -> "Task almost".equals(label.getText())).orElseThrow();
            JPopupMenu menu = ((JComponent) task.getParent()).getComponentPopupMenu();
            List<JMenuItem> items = menu == null ? List.of() : Arrays.stream(menu.getComponents())
                .map(JMenuItem.class::cast).collect(Collectors.toList());
            assertEquals(expectedItems, items.stream().map(JMenuItem::getText).collect(Collectors.toList()));

            if (selectedItem != null) {
                items.get(expectedItems.indexOf(selectedItem)).doClick(0);
                expectedAction.accept(verify(actions));
                if ("Mark complete".equals(selectedItem)) {
                    assertTrue(hasLabel(panel, "Completed Task almost"));
                }
            }
            verifyNoMoreInteractions(actions);
        });
    }

    private static Stream<Arguments> chapterActions() {
        AccountState upcoming = account().build();
        AccountState skipped = account().skippedTaskIds(Set.of(ALMOST_TASK)).build();
        AccountState manual = account().manualCompletedTaskIds(Set.of(ALMOST_TASK)).build();
        AccountState automatic = account().skillLevels(Map.of(Skill.THIEVING, 20, Skill.AGILITY, 2)).build();
        List<String> upcomingItems = List.of("Pin task", "Skip", "Mark complete");
        List<String> skippedItems = List.of("Unskip", "Mark complete");
        return Stream.of(
            chapterAction(upcoming, upcomingItems, "Pin task", actions -> actions.focusTask(ALMOST_TASK)),
            chapterAction(upcoming, upcomingItems, "Skip", actions -> actions.skipTask(ALMOST_TASK)),
            chapterAction(upcoming, upcomingItems, "Mark complete", actions -> actions.completeTask(ALMOST_TASK)),
            chapterAction(skipped, skippedItems, "Unskip", actions -> actions.unskipTask(ALMOST_TASK)),
            chapterAction(skipped, skippedItems, "Mark complete", actions -> actions.completeTask(ALMOST_TASK)),
            chapterAction(manual, List.of("Unmark complete"), "Unmark complete",
                actions -> actions.unmarkTaskCompleted(ALMOST_TASK)),
            Arguments.of(automatic, List.of(), null, null));
    }

    private static Arguments chapterAction(
        AccountState state, List<String> items, String selected, Consumer<AutopilotPanelActions> expectedAction) {
        return Arguments.of(state, items, selected, expectedAction);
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

    private static void assertLayoutsAndPaints(AutopilotPanel panel) {
        Dimension minimum = panel.getMinimumSize();
        Dimension preferred = panel.getPreferredSize();
        panel.getMaximumSize();
        assertTrue(minimum.width > 0 && minimum.height > 0, "minimum=" + minimum);
        assertTrue(preferred.width > 0 && preferred.height > 0, "preferred=" + preferred);

        panel.setSize(PluginPanel.PANEL_WIDTH, 600);
        layout(panel);
        BufferedImage canvas = new BufferedImage(PluginPanel.PANEL_WIDTH, 600, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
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

    private AutopilotPanel suggestionsPanel() {
        AutopilotPanel panel = panel();
        panel.updateState(view(MAIN_ROUTE, account().build()));
        panel.showSuggestionsTab();
        return panel;
    }

    private static void selectFilters(AutopilotPanel panel) {
        click(panel, "Quick");
        click(panel, "Filters");
        combo(panel, "Category").setSelectedIndex(TaskCategory.SKILL.ordinal() + 1);
        combo(panel, "Duration").setSelectedIndex(1);
        panel.setIncludeAlmostReady(false);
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
        return new SessionViewSnapshot(
            SessionPhase.SYNCED, Optional.of(engine.evaluate(request)), request.getAccountState());
    }

    private static AccountState.Builder account() {
        return AccountState.builder().skillLevels(Map.of(Skill.THIEVING, 5, Skill.AGILITY, 2));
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
        TaskDefinition afk = task(AFK_TASK, TaskCategory.SKILL).tags(Set.of(TaskTag.AFK)).estimatedMinutes(30).build();
        TaskDefinition almost = task(ALMOST_TASK, TaskCategory.SKILL)
            .prerequisites(new AllOfRequirement(List.of(
                new SkillRequirement(Skill.THIEVING, 10), new SkillRequirement(Skill.AGILITY, 2))))
            .completion(new SkillRequirement(Skill.THIEVING, 20))
            .build();
        TaskDefinition quest = task(QUEST_TASK, TaskCategory.QUEST)
            .prerequisites(new SkillRequirement(Skill.THIEVING, 5))
            .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 500, "Coins")))
            .steps(List.of(StepDefinition.builder(StepType.DO_QUEST, "Finish Waterfall Quest")
                .quest(Quest.WATERFALL_QUEST).build()))
            .build();
        RouteDefinition first = RouteDefinition.builder(MAIN_ROUTE, "Early route", "Test data")
            .chapters(List.of(new ChapterDefinition("starter", CHAPTER_TITLE, List.of(QUICK_TASK, ALMOST_TASK))))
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
        return find(panel, AbstractButton.class, button -> hasButtonName(button, text)).isPresent();
    }

    private static void click(AutopilotPanel panel, String text) {
        button(panel, text).doClick(0);
    }
}
