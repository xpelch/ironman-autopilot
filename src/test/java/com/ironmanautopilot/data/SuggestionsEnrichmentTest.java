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
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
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
import java.net.URI;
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
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

final class SuggestionsEnrichmentTest {
    private static final String ROUTE_ID = "bruhsailer";
    private static final int STANDALONE_SUGGESTION_COUNT = 26;
    private static final String WIKI_PREFIX = "https://oldschool.runescape.wiki/w/";
    private static final int PANEL_HEIGHT = 600;
    private static final GuideCatalog CATALOG = GuideRepository.loadFromClasspath(new Gson());
    private static final Set<String> ROUTE_TASK_IDS = Set.copyOf(
        CATALOG.findRoute(ROUTE_ID).orElseThrow().getOrderedTaskIds());

    @Test
    void loadFromClasspath_standaloneSuggestions_includesEveryTask() {
        assertEquals(STANDALONE_SUGGESTION_COUNT, standaloneTaskIds().count());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("standaloneTaskIds")
    void loadFromClasspath_standaloneTask_hasSummaryAndWikiLink(String taskId) {
        TaskDefinition task = CATALOG.getTask(taskId);
        assertFalse(task.getSummary().orElseThrow().isBlank(), taskId + " summary");
        String wikiUrl = task.getWikiUrl().orElseThrow();
        URI wiki = URI.create(wikiUrl);

        assertTrue(wikiUrl.startsWith(WIKI_PREFIX), taskId + " wikiUrl");
        assertTrue(wiki.getPath().length() > "/w/".length(), taskId + " wiki page");
        assertFalse(task.getSteps().isEmpty(), taskId + " steps");
    }

    @ParameterizedTest(name = "{0} step {1}")
    @MethodSource("standaloneSteps")
    void loadFromClasspath_standaloneStep_hasLocationAndTips(String taskId, int index, StepDefinition step) {
        String context = taskId + " step " + index;

        assertFalse(step.getLocationHint().orElseThrow().isBlank(), context + " locationHint");
        assertTrue(step.getTips().size() >= 1 && step.getTips().size() <= 2, context + " tip count");
        assertTrue(step.getTips().stream().noneMatch(String::isBlank), context + " tips");
        assertTrue(step.getWorldPoint().isPresent(), context + " location or reward vendor");
    }

    @ParameterizedTest(name = "{0} step {1}")
    @MethodSource("standaloneQuestSteps")
    void loadFromClasspath_standaloneQuestStep_hasQuestStartTarget(String taskId, int index, StepDefinition step) {
        String context = taskId + " step " + index;

        assertTrue(step.getWorldPoint().isPresent(), context + " quest start location");
        assertFalse(step.getLocationHint().orElseThrow().isBlank(), context + " quest start hint");
        assertTrue(!step.getNpcIds().isEmpty() || !step.getObjectIds().isEmpty(), context + " quest start target");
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

    private static Stream<Arguments> standaloneQuestSteps() {
        return standaloneTaskIds().map(CATALOG::getTask).flatMap(task ->
            IntStream.range(0, task.getSteps().size())
                .filter(index -> task.getSteps().get(index).getType() == StepType.DO_QUEST)
                .mapToObj(index -> Arguments.of(task.getId(), index + 1, task.getSteps().get(index))));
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
        assertChildrenFit(card, card);
    }

    private static void assertChildrenFit(Container parent, Container card) {
        for (Component child : parent.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            Rectangle bounds = SwingUtilities.convertRectangle(parent, child.getBounds(), card);
            assertTrue(bounds.x >= 0 && bounds.x + bounds.width <= card.getWidth(), child.toString());
            if (child instanceof JLabel || child instanceof AbstractButton) {
                assertTrue(child.getWidth() >= child.getPreferredSize().width, child.toString());
            }
            if (child instanceof Container) {
                assertChildrenFit((Container) child, card);
            }
        }
    }
}
