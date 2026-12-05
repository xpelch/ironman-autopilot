package com.ironmanautopilot.ui;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.testsupport.SwingTestComponents.button;
import static com.ironmanautopilot.testsupport.SwingTestComponents.find;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.AutopilotEngine;
import com.ironmanautopilot.engine.AutopilotRequest;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import com.ironmanautopilot.ui.model.AutopilotPanelState;
import com.ironmanautopilot.ui.model.UndoAction;
import com.ironmanautopilot.ui.model.UndoActionType;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import net.runelite.api.Skill;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

final class AutopilotRouteViewInteractionTest {
    private static final String NO_WIKI_TASK = "starter";
    private static final String WIKI_TASK = "wiki";
    private static final String COMPLETED_TASK = "completed";
    private static final String SKIPPED_TASK = "skipped";
    private static final String WIKI_URL = "https://oldschool.runescape.wiki/w/Thieving";

    private final AutopilotPanelActions actions = mock(AutopilotPanelActions.class);
    private final Runnable showAutopilot = mock(Runnable.class);
    private final AtomicReference<Optional<UndoAction>> undo = new AtomicReference<>(Optional.empty());

    @ParameterizedTest
    @EnumSource(RowTarget.class)
    void click_incompleteTask_focusesTask(RowTarget target) throws Exception {
        withRuneLiteLookAndFeel(() -> {
            JLabel title = chapterTask(WIKI_TASK);
            Component component = target.component(title);
            JPopupMenu menu = ((JComponent) component).getComponentPopupMenu();
            assertSame(((JComponent) title.getParent()).getComponentPopupMenu(), menu);
            assertTrue(Arrays.stream(menu.getComponents()).map(JMenuItem.class::cast)
                .anyMatch(item -> "Open Wiki".equals(item.getText())));
            assertTrue(Arrays.stream(menu.getComponents()).map(JMenuItem.class::cast)
                .anyMatch(item -> "Pin task".equals(item.getText())));
            assertEquals(Cursor.HAND_CURSOR, component.getCursor().getType());

            click(component, MouseEvent.BUTTON1, false);

            verify(actions).focusTask(WIKI_TASK);
            verifyNoMoreInteractions(actions);
        });
    }

    @ParameterizedTest
    @CsvSource({"ROW, true", "TITLE, false", "ICON, true"})
    void click_rightButton_doesNotFocusTask(RowTarget target, boolean popupTrigger) throws Exception {
        withRuneLiteLookAndFeel(() -> {
            Component component = target.component(chapterTask(WIKI_TASK));

            click(component, MouseEvent.BUTTON3, popupTrigger);

            verifyNoInteractions(actions);
        });
    }

    @ParameterizedTest
    @CsvSource({"true,false,false", "false,true,false", "false,false,true"})
    void click_leftButtonPopupTrigger_doesNotFocusTask(boolean pressPopup, boolean releasePopup, boolean control) throws Exception {
        withRuneLiteLookAndFeel(() -> {
            JLabel title = chapterTask(WIKI_TASK);

            int modifiers = control ? MouseEvent.CTRL_DOWN_MASK : 0;
            for (MouseListener listener : title.getMouseListeners()) {
                listener.mousePressed(new MouseEvent(title, MouseEvent.MOUSE_PRESSED, 0L, modifiers,
                    1, 1, 1, pressPopup, MouseEvent.BUTTON1));
                listener.mouseReleased(new MouseEvent(title, MouseEvent.MOUSE_RELEASED, 0L, 0,
                    1, 1, 1, releasePopup, MouseEvent.BUTTON1));
                listener.mouseClicked(new MouseEvent(title, MouseEvent.MOUSE_CLICKED, 0L, 0,
                    1, 1, 1, false, MouseEvent.BUTTON1));
            }

            verifyNoInteractions(actions);
        });
    }

    @Test
    void click_leftButtonClickPopupTrigger_doesNotFocusTask() throws Exception {
        withRuneLiteLookAndFeel(() -> {
            click(chapterTask(WIKI_TASK), MouseEvent.BUTTON1, true);
            verifyNoInteractions(actions);
        });
    }

    @ParameterizedTest
    @CsvSource({"completed, ROW", "completed, TITLE", "completed, ICON", "skipped, ROW", "skipped, TITLE", "skipped, ICON"})
    void click_nonPinnableTask_doesNotFocusTask(String taskId, RowTarget target) throws Exception {
        withRuneLiteLookAndFeel(() -> {
            Component component = target.component(chapterTask(taskId));
            assertEquals(Cursor.DEFAULT_CURSOR, component.getCursor().getType());

            click(component, MouseEvent.BUTTON1, false);

            verifyNoInteractions(actions);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {WIKI_TASK, COMPLETED_TASK})
    void openWiki_taskWithWikiLink_opensUrlWithoutChangingState(String taskId) throws Exception {
        withRuneLiteLookAndFeel(() -> {
            JLabel title = chapterTask(taskId);
            JPopupMenu menu = title.getComponentPopupMenu();
            JMenuItem wiki = Arrays.stream(menu.getComponents())
                .map(JMenuItem.class::cast)
                .filter(item -> "Open Wiki".equals(item.getText()))
                .findFirst().orElseThrow();
            UndoAction pendingUndo = new UndoAction(UndoActionType.SKIPPED, SKIPPED_TASK, "Task skipped");
            undo.set(Optional.of(pendingUndo));

            wiki.doClick(0);

            verify(actions).openWiki(WIKI_URL);
            verifyNoMoreInteractions(actions);
            verifyNoInteractions(showAutopilot);
            assertEquals(Optional.of(pendingUndo), undo.get());
        });
    }

    @Test
    void taskMenu_taskWithoutWikiLink_omitsOpenWiki() throws Exception {
        withRuneLiteLookAndFeel(() -> {
            JLabel title = chapterTask(NO_WIKI_TASK);
            JPopupMenu menu = title.getComponentPopupMenu();

            assertTrue(Arrays.stream(menu.getComponents()).map(JMenuItem.class::cast)
                .noneMatch(item -> "Open Wiki".equals(item.getText())));
        });
    }

    private JLabel chapterTask(String taskId) {
        RouteDefinition route = route("main", NO_WIKI_TASK, WIKI_TASK, COMPLETED_TASK, SKIPPED_TASK);
        GuideCatalog catalog = GuideCatalog.of(List.of(
            task(NO_WIKI_TASK).build(),
            task(WIKI_TASK).wikiUrl(WIKI_URL).build(),
            task(COMPLETED_TASK).wikiUrl(WIKI_URL).completion(new SkillRequirement(Skill.THIEVING, 2)).build(),
            task(SKIPPED_TASK).build()), List.of(route));
        RequirementEvaluator evaluator = new RequirementEvaluator(catalog);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.THIEVING, 2))
            .skippedTaskIds(Set.of(SKIPPED_TASK)).build();
        AutopilotEngine engine = new AutopilotEngine(catalog, evaluator);
        SessionViewSnapshot snapshot = new SessionViewSnapshot(SessionPhase.SYNCED,
            Optional.of(engine.evaluate(AutopilotRequest.builder(route.getId(), state).build())), state);
        SidebarActions sidebarActions = new SidebarActions(actions, undo::set, showAutopilot);
        AutopilotRouteView view = new AutopilotRouteView(List.of(route),
            new AutopilotRouteView.Controls(mock(UiSpriteProvider.class), sidebarActions, () -> {}));
        view.update(AutopilotPanelState.from(catalog, evaluator, snapshot));

        button(view, "Start").doClick(0);
        Container chapter = button(view, "Start").getParent();
        return find(chapter, JLabel.class, label -> ("Task " + taskId).equals(label.getText())).orElseThrow();
    }

    private static void click(Component component, int mouseButton, boolean popupTrigger) {
        MouseEvent event = new MouseEvent(component, MouseEvent.MOUSE_CLICKED, 0L, 0,
            1, 1, 1, popupTrigger, mouseButton);

        if (popupTrigger) {
            for (MouseListener listener : component.getMouseListeners()) {
                listener.mouseClicked(event);
            }
            return;
        }

        component.dispatchEvent(event);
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

    private enum RowTarget {
        ROW, TITLE, ICON;

        Component component(JLabel title) {
            JPanel row = (JPanel) title.getParent();
            switch (this) {
                case ROW:
                    return row;
                case TITLE:
                    return title;
                case ICON:
                    return ((BorderLayout) row.getLayout()).getLayoutComponent(BorderLayout.WEST);
                default:
                    throw new IllegalArgumentException("Unsupported row target: " + this);
            }
        }
    }
}
