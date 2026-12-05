package com.ironmanautopilot.data;

import static com.ironmanautopilot.testsupport.SwingTestComponents.button;
import static com.ironmanautopilot.testsupport.SwingTestComponents.find;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasLabel;
import static com.ironmanautopilot.testsupport.SwingTestComponents.suggestionCard;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.Gson;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.QuestHandoffMode;
import com.ironmanautopilot.engine.TaskStepCursor;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import com.ironmanautopilot.ui.AutopilotPanel;
import com.ironmanautopilot.ui.AutopilotPanelActions;
import com.ironmanautopilot.ui.UiSpriteProvider;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.CsvSource;

final class GuideEnrichmentIntegrationTest {
    private static final String ROUTE_ID = "bruhsailer";
    private static final int PANEL_HEIGHT = 600;
    private static final GuideCatalog CATALOG = GuideRepository.loadFromClasspath(new Gson());
    private static final Set<String> ROUTE_TASK_IDS = Set.copyOf(
        CATALOG.findRoute(ROUTE_ID).orElseThrow().getOrderedTaskIds());

    @ParameterizedTest(name = "{0} step {1}")
    @MethodSource("standaloneSteps")
    void loadFromClasspath_standaloneStep_hasDestination(String taskId, int index, StepDefinition step) {
        String context = taskId + " step " + index;

        assertTrue(step.getWorldPoint().isPresent(), context + " location or reward vendor");
    }

    private static Stream<String> standaloneTaskIds() {
        return CATALOG.getAllTasks().stream().map(TaskDefinition::getId)
            .filter(taskId -> !ROUTE_TASK_IDS.contains(taskId));
    }

    private static Stream<Arguments> standaloneSteps() {
        return standaloneTaskIds().map(CATALOG::getTask).flatMap(task ->
            IntStream.range(0, task.getSteps().size())
                .mapToObj(index -> Arguments.of(task.getId(), index + 1, task.getSteps().get(index))));
    }

    @ParameterizedTest
    @CsvSource({
        "quest_cooks_assistant, COOKS_ASSISTANT",
        "quest_recipe_for_disaster, RECIPE_FOR_DISASTER__CULINAROMANCER",
        "quest_song_of_the_elves, SONG_OF_THE_ELVES",
        "quest_dragon_slayer_ii, DRAGON_SLAYER_II",
        "quest_desert_treasure_ii, DESERT_TREASURE_II__THE_FALLEN_EMPIRE"
    })
    void evaluate_bundledQuest_yieldsGuidanceWhenStarted(String taskId, Quest quest) {
        TaskDefinition task = CATALOG.getTask(taskId);
        int index = IntStream.range(0, task.getSteps().size())
            .filter(stepIndex -> task.getSteps().get(stepIndex).getQuest().filter(quest::equals).isPresent())
            .findFirst().orElseThrow();
        StepDefinition step = task.getSteps().get(index);
        AutopilotEngine engine = new AutopilotEngine(CATALOG, new RequirementEvaluator(CATALOG));
        AccountState initial = AccountState.builder().questStates(Map.of(quest, QuestState.NOT_STARTED)).build();
        AccountState started = AccountState.builder().questStates(Map.of(quest, QuestState.IN_PROGRESS)).build();
        Optional<TaskStepCursor> cursor = Optional.of(new TaskStepCursor(taskId, index));

        AutopilotSnapshot before = engine.evaluate(AutopilotRequest.builder(ROUTE_ID, initial)
            .focusedTaskId(taskId).stepCursor(cursor).build());
        AutopilotSnapshot after = engine.evaluate(AutopilotRequest.builder(ROUTE_ID, started)
            .focusedTaskId(taskId).stepCursor(cursor).build());

        assertEquals(Optional.of(step), before.getActiveStep());
        assertEquals(QuestHandoffMode.GO_TO_START, before.getQuestHandoffMode());
        assertEquals(step.getWorldPoint(), before.getNavigationTarget());
        assertEquals(step.getNpcIds(), before.getHighlightNpcIds());
        assertEquals(step.getObjectIds(), before.getHighlightObjectIds());
        assertEquals(Optional.of(step), after.getActiveStep());
        assertEquals(QuestHandoffMode.IN_PROGRESS_HANDOFF, after.getQuestHandoffMode());
        assertTrue(after.getNavigationTarget().isEmpty());
        assertTrue(after.getHighlightNpcIds().isEmpty());
        assertTrue(after.getHighlightObjectIds().isEmpty());
    }

    private static Stream<Arguments> catalogSteps() {
        return CATALOG.getAllTasks().stream().flatMap(task ->
            IntStream.range(0, task.getSteps().size()).mapToObj(index -> Arguments.of(task.getId(), index)));
    }

    @ParameterizedTest(name = "{0} step {1}")
    @MethodSource("catalogSteps")
    void layoutAndPaint_everyBundledActiveStep_fitsRuneLiteSidebar(String taskId, int index) throws Exception {
        TaskDefinition task = CATALOG.getTask(taskId);
        AccountState state = AccountState.builder().build();
        RequirementEvaluator evaluator = new RequirementEvaluator(CATALOG);
        AutopilotEngine engine = new AutopilotEngine(CATALOG, evaluator);
        AutopilotRequest request = AutopilotRequest.builder(ROUTE_ID, state).focusedTaskId(taskId)
            .stepCursor(Optional.of(new TaskStepCursor(taskId, index))).build();
        SessionViewSnapshot view = snapshot(engine, request);
        assertEquals(taskId, view.getAutopilotSnapshot().orElseThrow().getActiveTask().orElseThrow().getId());
        assertEquals(index, view.getAutopilotSnapshot().orElseThrow().getActiveStepIndex());

        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel previous = UIManager.getLookAndFeel();
            try {
                UIManager.setLookAndFeel(new RuneLiteLAF());
                AutopilotPanel panel = new AutopilotPanel(CATALOG, new SuggestionEngine(CATALOG, evaluator),
                    new AutopilotPanel.Controls(sprites(), mock(AutopilotPanelActions.class)));
                panel.updateState(view);
                layoutAndPaint(panel);
                JLabel summary = find(panel, JLabel.class, label -> label.getText() != null
                    && label.getText().contains(task.getSummary().orElseThrow())).orElseThrow();
                assertCardFits(panel, summary.getParent().getParent());
            } catch (javax.swing.UnsupportedLookAndFeelException exception) {
                throw new AssertionError(exception);
            } finally {
                restoreLookAndFeel(previous);
            }
        });
    }

    @Test
    void layoutAndPaint_enrichedSuggestionsAndPinnedTask_fitRuneLiteSidebar() throws Exception {
        TaskDefinition shrimp = CATALOG.getTask("suggest_shrimp");
        TaskDefinition fishing = CATALOG.getTask("suggest_starter_fishing");
        AccountState state = AccountState.builder().skippedTaskIds(ROUTE_TASK_IDS).build();
        AutopilotPanelActions actions = mock(AutopilotPanelActions.class);
        RequirementEvaluator evaluator = new RequirementEvaluator(CATALOG);
        AutopilotEngine engine = new AutopilotEngine(CATALOG, evaluator);

        assertTrue(GraphicsEnvironment.isHeadless());
        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel previous = UIManager.getLookAndFeel();
            try {
                UIManager.setLookAndFeel(new RuneLiteLAF());
                AutopilotPanel panel = new AutopilotPanel(CATALOG, new SuggestionEngine(CATALOG, evaluator),
                    new AutopilotPanel.Controls(sprites(), actions));
                panel.updateState(snapshot(engine, AutopilotRequest.builder(ROUTE_ID, state).build()));
                panel.showSuggestionsTab();

                layoutAndPaint(panel);
                Container shrimpCard = suggestionCard(panel, shrimp.getTitle());
                assertCardFits(panel, shrimpCard);
                assertCardFits(panel, suggestionCard(panel, fishing.getTitle()));
                button(shrimpCard, "Start task").doClick(0);
                verify(actions).focusTask(shrimp.getId());

                panel.updateState(snapshot(engine, AutopilotRequest.builder(ROUTE_ID, state)
                    .focusedTaskId(shrimp.getId()).build()));

                assertEquals(AutopilotPanel.Tab.AUTOPILOT, panel.getSelectedTab());
                assertTrue(hasLabel(panel, "Pinned from Suggestions"));
                JLabel summary = find(panel, JLabel.class, label -> label.getText() != null
                    && label.getText().contains(shrimp.getSummary().orElseThrow())).orElseThrow();
                StepDefinition step = shrimp.getSteps().get(0);
                assertTrue(hasLabel(panel, "swamp coast, south of the castle"));
                step.getTips().forEach(tip -> assertTrue(hasLabel(panel, tip), tip));
                layoutAndPaint(panel);
                assertCardFits(panel, summary.getParent().getParent());
                button(panel, "Wiki").doClick(0);
                verify(actions).openWiki(shrimp.getWikiUrl().orElseThrow());
            } catch (javax.swing.UnsupportedLookAndFeelException exception) {
                throw new AssertionError(exception);
            } finally {
                restoreLookAndFeel(previous);
            }
        });
    }

    private static void restoreLookAndFeel(LookAndFeel previous) {
        try {
            UIManager.setLookAndFeel(previous);
        } catch (javax.swing.UnsupportedLookAndFeelException exception) {
            throw new AssertionError(exception);
        }
    }

    private static UiSpriteProvider sprites() {
        UiSpriteProvider sprites = mock(UiSpriteProvider.class);
        when(sprites.getPluginIcon()).thenReturn(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB));
        return sprites;
    }

    private static SessionViewSnapshot snapshot(AutopilotEngine engine, AutopilotRequest request) {
        return new SessionViewSnapshot(SessionPhase.SYNCED, Optional.of(engine.evaluate(request)),
            request.getAccountState());
    }

    private static void layoutAndPaint(AutopilotPanel panel) {
        panel.setSize(PluginPanel.PANEL_WIDTH, PANEL_HEIGHT);
        layout(panel);
        BufferedImage canvas = new BufferedImage(PluginPanel.PANEL_WIDTH, PANEL_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
        }
    }

    private static void layout(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container) {
                layout((Container) child);
            }
        }
    }

    private static void assertCardFits(AutopilotPanel panel, Container card) {
        JScrollPane scroll = find(panel, JScrollPane.class, component -> true).orElseThrow();
        Rectangle bounds = SwingUtilities.convertRectangle(card.getParent(), card.getBounds(), scroll.getViewport().getView());

        assertFalse(scroll.getHorizontalScrollBar().isVisible());
        assertTrue(card.getWidth() > 0 && card.getHeight() > 0);
        assertTrue(bounds.x >= 0 && bounds.x + bounds.width <= scroll.getViewport().getWidth(), bounds.toString());
        assertTrue(bounds.y >= 0 && bounds.y + bounds.height <= scroll.getViewport().getView().getHeight(),
            bounds.toString());
        assertChildrenFit(card, card);

        BufferedImage canvas = new BufferedImage(card.getWidth(), card.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = canvas.createGraphics();
        try {
            card.paint(graphics);
        } finally {
            graphics.dispose();
        }
    }

    private static void assertChildrenFit(Container parent, Container card) {
        for (Component child : parent.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            Rectangle bounds = SwingUtilities.convertRectangle(parent, child.getBounds(), card);
            assertTrue(child.getX() >= 0 && child.getX() + child.getWidth() <= parent.getWidth(), child.toString());
            assertTrue(child.getY() >= 0 && child.getY() + child.getHeight() <= parent.getHeight(), child.toString());
            assertTrue(bounds.x >= 0 && bounds.x + bounds.width <= card.getWidth(), child.toString());
            assertTrue(bounds.y >= 0 && bounds.y + bounds.height <= card.getHeight(), child.toString());
            if (child instanceof JLabel || child instanceof AbstractButton) {
                assertTrue(child.getWidth() >= child.getPreferredSize().width, child.toString());
                assertTrue(child.getHeight() >= child.getPreferredSize().height, child.toString());
            }
            if (child instanceof Container) {
                assertChildrenFit((Container) child, card);
            }
        }
    }
}
