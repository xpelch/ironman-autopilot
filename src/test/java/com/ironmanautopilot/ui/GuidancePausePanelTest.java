package com.ironmanautopilot.ui;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.testsupport.SwingTestComponents.button;
import static com.ironmanautopilot.testsupport.SwingTestComponents.find;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasButtonName;
import static com.ironmanautopilot.testsupport.SwingTestComponents.hasLabel;
import static com.ironmanautopilot.ui.theme.OsrsTheme.OSRS_AMBER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Optional;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

final class GuidancePausePanelTest {
    private final GuideCatalog catalog = GuideCatalog.of(
        List.of(task("task").build()), List.of(route("route", "task")));
    private final AutopilotPanelActions actions = mock(AutopilotPanelActions.class);

    @ParameterizedTest
    @EnumSource(value = SessionPhase.class, names = {"SYNCING", "SYNCED"})
    void updateState_loggedIn_toggleFitsAndDispatchesPauseAndResume(SessionPhase phase) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LookAndFeel previous = UIManager.getLookAndFeel();
            setLookAndFeel(new RuneLiteLAF());
            try {
                AutopilotPanel panel = panel();
                assertFalse(hasToggle(panel, "Pause"));
                assertFalse(hasToggle(panel, "Resume"));

                panel.updateState(view(phase, false));
                assertTrue(hasLabel(panel, "Overlays active"));
                assertFalse(hasToggle(panel, "Resume"));
                assertFitsAndPaints(panel, "Pause", "Overlays active");
                button(panel, "Pause").doClick(0);
                verify(actions).setGuidancePaused(true);

                panel.updateState(view(phase, true));
                assertFalse(hasToggle(panel, "Pause"));
                assertFitsAndPaints(panel, "Resume", "Overlays paused");
                JLabel label = find(panel, JLabel.class, candidate -> "Overlays paused".equals(candidate.getText()))
                    .orElseThrow();
                assertEquals(OSRS_AMBER, label.getForeground());
                button(panel, "Resume").doClick(0);
                verify(actions).setGuidancePaused(false);

                panel.updateState(view(SessionPhase.OFFLINE, true));
                assertFalse(hasToggle(panel, "Pause"));
                assertFalse(hasToggle(panel, "Resume"));
                assertFalse(hasLabel(panel, "Overlays paused"));
                verifyNoMoreInteractions(actions);
            } finally {
                setLookAndFeel(previous);
            }
        });
    }

    private AutopilotPanel panel() {
        UiSpriteProvider sprites = mock(UiSpriteProvider.class);
        when(sprites.getPluginIcon()).thenReturn(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB));
        return new AutopilotPanel(catalog, new SuggestionEngine(catalog, new RequirementEvaluator(catalog)),
            new AutopilotPanel.Controls(sprites, actions));
    }

    private SessionViewSnapshot view(SessionPhase phase, boolean paused) {
        AccountState account = AccountState.builder().build();
        if (phase == SessionPhase.SYNCED) {
            AutopilotEngine engine = new AutopilotEngine(catalog, new RequirementEvaluator(catalog));
            return new SessionViewSnapshot(phase,
                Optional.of(engine.evaluate(AutopilotRequest.builder("route", account).build())), account).withGuidancePaused(paused);
        }

        return new SessionViewSnapshot(phase, Optional.empty(), account).withGuidancePaused(paused);
    }

    private static boolean hasToggle(AutopilotPanel panel, String text) {
        return find(panel, AbstractButton.class, candidate -> hasButtonName(candidate, text)).isPresent();
    }

    private static void assertFitsAndPaints(AutopilotPanel panel, String text, String status) {
        panel.setSize(PluginPanel.PANEL_WIDTH, 600);
        layout(panel);
        AbstractButton toggle = button(panel, text);
        JLabel label = find(panel, JLabel.class, candidate -> status.equals(candidate.getText())).orElseThrow();
        Rectangle buttonBounds = SwingUtilities.convertRectangle(toggle.getParent(), toggle.getBounds(), panel);
        Rectangle labelBounds = SwingUtilities.convertRectangle(label.getParent(), label.getBounds(), panel);
        assertTrue(new Rectangle(panel.getSize()).contains(buttonBounds));
        assertTrue(new Rectangle(panel.getSize()).contains(labelBounds));
        assertTrue(toggle.getWidth() >= toggle.getPreferredSize().width);
        assertTrue(label.getWidth() >= label.getPreferredSize().width);
        assertFalse(buttonBounds.intersects(labelBounds));

        BufferedImage canvas = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_ARGB);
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

    private static void setLookAndFeel(LookAndFeel lookAndFeel) {
        try {
            UIManager.setLookAndFeel(lookAndFeel);
        } catch (UnsupportedLookAndFeelException exception) {
            throw new AssertionError(exception);
        }
    }
}
