package com.ironmanautopilot.ui;

import static com.ironmanautopilot.ui.SidebarStyle.*;
import static com.ironmanautopilot.ui.theme.OsrsTheme.*;

import com.ironmanautopilot.engine.RouteTaskStatus;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.ui.model.AutopilotPanelState;
import com.ironmanautopilot.ui.model.ChapterViewModel;
import com.ironmanautopilot.ui.model.RouteTaskRowViewModel;
import com.ironmanautopilot.ui.theme.OsrsBevelBorder;
import com.ironmanautopilot.ui.theme.OsrsIcons;
import com.ironmanautopilot.ui.theme.OsrsProgressBar;
import com.ironmanautopilot.ui.theme.OsrsShadowLabel;
import com.ironmanautopilot.ui.theme.OsrsStoneButton.Variant;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;

final class AutopilotRouteView extends JPanel {
    private final SidebarActions actions;
    private final JComboBox<RouteChoice> routeSelector;
    private final OsrsProgressBar progress = new OsrsProgressBar(OsrsProgressBar.Variant.ROUTE);
    private final JPanel skipped = line();
    private final OsrsShadowLabel skippedCount = small("", OSRS_MUTED);
    private final ActiveTaskCard activeTask;
    private final JPanel completed;
    private final JPanel chapters = column();
    private final Set<String> expandedChapters = new HashSet<>();
    private Optional<String> routeId = Optional.empty();
    private List<ChapterViewModel> chapterModels = List.of();
    private boolean syncingRoute;

    AutopilotRouteView(List<RouteDefinition> routes, Controls controls) {
        actions = controls.actions;
        activeTask = new ActiveTaskCard(controls.sprites, actions);
        completed = completedCard(controls.browseSuggestions);
        routeSelector = new JComboBox<>(routes.stream().map(RouteChoice::new).toArray(RouteChoice[]::new));

        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setOpaque(false);
        setAlignmentX(Component.LEFT_ALIGNMENT);
        styleCombo(routeSelector);
        routeSelector.getAccessibleContext().setAccessibleName("Active route");
        routeSelector.addActionListener(event -> onRouteSelected());

        skipped.add(skippedCount, BorderLayout.WEST);
        skipped.add(link("Reset", () -> actions.run(AutopilotPanelActions::resetSkippedTasks)), BorderLayout.EAST);
        skipped.setVisible(false);
        add(routeSelector);
        add(Box.createVerticalStrut(ROW_GAP));
        add(progress);
        add(skipped);
        add(Box.createVerticalStrut(ROW_GAP));
        add(activeTask);
        add(completed);
        add(Box.createVerticalStrut(ROW_GAP));
        add(chapters);
    }

    void update(AutopilotPanelState state) {
        if (!routeId.equals(state.getActiveRouteId())) {
            routeId = state.getActiveRouteId();
            expandedChapters.clear();
            syncRouteSelector();
        }

        activeTask.update(state.getActiveTask());
        activeTask.setVisible(state.getActiveTask().isPresent());
        completed.setVisible(state.isRouteCompleted() && state.getActiveTask().isEmpty());
        skippedCount.setText(state.getSkippedCount() + " skipped");
        skipped.setVisible(state.getSkippedCount() > 0);
        progress.setPercent(state.getProgressPercent());
        progress.setToolTipText(state.getCompletedCount() + " / " + state.getTotalCount() + " tasks complete");

        if (!chapterModels.equals(state.getChapters())) {
            chapterModels = state.getChapters();
            renderChapters();
        }
    }

    void resetSessionView() {
        routeId = Optional.empty();
        expandedChapters.clear();
        activeTask.update(Optional.empty());
        chapterModels = List.of();
        renderChapters();
    }

    private void onRouteSelected() {
        RouteChoice selected = (RouteChoice) routeSelector.getSelectedItem();

        if (!syncingRoute && selected != null && routeId.filter(selected.routeId::equals).isEmpty()) {
            actions.run(actions -> actions.selectRoute(selected.routeId));
        }
    }

    private void syncRouteSelector() {
        syncingRoute = true;

        try {
            for (int index = 0; index < routeSelector.getItemCount(); index++) {
                RouteChoice choice = routeSelector.getItemAt(index);
                if (routeId.filter(choice.routeId::equals).isPresent()) {
                    routeSelector.setSelectedItem(choice);
                    return;
                }
            }
        } finally {
            syncingRoute = false;
        }
    }

    private static JPanel completedCard(Runnable browseSuggestions) {
        JPanel card = column();
        stoneSurface(card);
        OsrsShadowLabel title = label("Route complete!", OSRS_ORANGE);
        title.setFont(boldFont());
        title.setIcon(OsrsIcons.check(OSRS_GREEN));
        card.add(title);
        card.add(Box.createVerticalStrut(ROW_GAP));
        card.add(button("Browse Suggestions", Variant.STONE, browseSuggestions));
        return card;
    }

    private void renderChapters() {
        chapters.removeAll();

        for (ChapterViewModel chapter : chapterModels) {
            chapters.add(chapter(chapter));
            chapters.add(Box.createVerticalStrut(ROW_GAP));
        }

        chapters.revalidate();
        chapters.repaint();
    }

    private JPanel chapter(ChapterViewModel chapter) {
        JPanel accordion = column();
        boolean expanded = expandedChapters.contains(chapter.getChapterId());
        JPanel trailing = row();
        trailing.add(small(chapter.getCompletedCount() + "/" + chapter.getTotalCount(), OSRS_MUTED));
        trailing.add(Box.createHorizontalStrut(ICON_GAP));
        trailing.add(icon(chevron(expanded, OSRS_MUTED)));

        OsrsShadowLabel title = label("", OSRS_ORANGE);
        title.setFont(boldFont());
        JButton header = disclosure(title, trailing);
        header.setBorder(new CompoundBorder(
            new OsrsBevelBorder(OsrsBevelBorder.Mode.RAISED), header.getBorder()));
        int titleWidth = BODY_WIDTH - header.getInsets().left - header.getInsets().right
            - ICON_GAP - trailing.getPreferredSize().width - 2;
        wrapped(chapter.getTitle(), title, titleWidth);
        header.getAccessibleContext().setAccessibleName(chapter.getTitle());
        header.addActionListener(event -> toggleChapter(chapter.getChapterId()));
        accordion.add(header);

        if (expanded) {
            chapter.getTasks().forEach(task -> accordion.add(taskRow(task)));
        }

        return accordion;
    }

    private void toggleChapter(String chapterId) {
        actions.clearUndo();
        if (!expandedChapters.add(chapterId)) {
            expandedChapters.remove(chapterId);
        }

        renderChapters();
    }

    private JPanel taskRow(RouteTaskRowViewModel task) {
        RouteTaskStatus status = task.getStatus();
        JPanel row = line();
        row.setOpaque(true);
        row.setBackground(task.isActive() ? STONE_ACTIVE_ROW : STONE_SURFACE);
        row.setBorder(new EmptyBorder(2, 4, 2, 4));

        JLabel icon = icon(statusIcon(status));
        JLabel title = wrapped(task.getTitle(), label("", statusColor(status)), BODY_WIDTH - 24);
        row.add(icon, BorderLayout.WEST);
        row.add(title, BorderLayout.CENTER);
        row.setComponentPopupMenu(taskMenu(task));
        icon.setInheritsPopupMenu(true);
        title.setInheritsPopupMenu(true);

        if (isPinnable(task)) {
            row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter pinListener = new MouseAdapter() {
                private boolean suppressFocus;

                @Override
                public void mousePressed(MouseEvent event) {
                    suppressFocus = isContextGesture(event);
                }

                @Override
                public void mouseReleased(MouseEvent event) {
                    suppressFocus |= isContextGesture(event);
                }

                @Override
                public void mouseClicked(MouseEvent event) {
                    boolean shouldFocus = !suppressFocus && !isContextGesture(event);
                    suppressFocus = false;
                    if (shouldFocus) {
                        actions.focus(task.getTaskId());
                    }
                }
            };
            row.addMouseListener(pinListener);
            icon.addMouseListener(pinListener);
            title.addMouseListener(pinListener);
        }

        return row;
    }

    private static boolean isContextGesture(MouseEvent event) {
        return event.isPopupTrigger() || event.isControlDown() || !SwingUtilities.isLeftMouseButton(event);
    }

    private static boolean isPinnable(RouteTaskRowViewModel task) {
        return task.getStatus() != RouteTaskStatus.COMPLETED && !task.isSkipped();
    }

    private JPopupMenu taskMenu(RouteTaskRowViewModel task) {
        JPopupMenu menu = new JPopupMenu();
        menu.setBackground(STONE_SURFACE);
        menu.setBorder(new OsrsBevelBorder(OsrsBevelBorder.Mode.RAISED));
        String taskId = task.getTaskId();

        if (isPinnable(task)) {
            addMenuItem(menu, "Pin task", () -> actions.focus(taskId));
            addMenuItem(menu, "Skip", () -> actions.skip(taskId, task.getTitle()));
        }

        if (task.isSkipped()) {
            addMenuItem(menu, "Unskip", () -> actions.run(actions -> actions.unskipTask(taskId)));
        }

        if (task.isManuallyCompleted()) {
            addMenuItem(menu, "Unmark complete", () -> actions.run(actions -> actions.unmarkTaskCompleted(taskId)));
        } else if (task.getStatus() != RouteTaskStatus.COMPLETED) {
            addMenuItem(menu, "Mark complete", () -> actions.complete(taskId, task.getTitle()));
        }

        task.getWikiUrl().ifPresent(url -> addMenuItem(menu, "Open Wiki", () -> actions.openWiki(url)));

        return menu.getComponentCount() > 0 ? menu : null;
    }

    private static void addMenuItem(JPopupMenu menu, String text, Runnable clicked) {
        JMenuItem item = new JMenuItem(text);
        item.setFont(bodyFont());
        item.setForeground(OSRS_TEXT);
        item.setBackground(STONE_SURFACE);
        item.addActionListener(event -> clicked.run());
        menu.add(item);
    }

    private static Icon statusIcon(RouteTaskStatus status) {
        Color color = statusColor(status);
        switch (status) {
            case COMPLETED:
                return OsrsIcons.check(color);
            case ACTIVE:
                return OsrsIcons.arrowRight(color);
            case SKIPPED:
                return OsrsIcons.cross(color);
            case UPCOMING:
                return OsrsIcons.bulletSquare(color);
            default:
                throw new IllegalArgumentException("Unsupported route task status: " + status);
        }
    }

    private static Color statusColor(RouteTaskStatus status) {
        switch (status) {
            case COMPLETED:
                return OSRS_GREEN;
            case ACTIVE:
                return OSRS_YELLOW;
            case SKIPPED:
            case UPCOMING:
                return OSRS_MUTED;
            default:
                throw new IllegalArgumentException("Unsupported route task status: " + status);
        }
    }

    static final class Controls {
        private final UiSpriteProvider sprites;
        private final SidebarActions actions;
        private final Runnable browseSuggestions;

        Controls(UiSpriteProvider sprites, SidebarActions actions, Runnable browseSuggestions) {
            this.sprites = sprites;
            this.actions = actions;
            this.browseSuggestions = browseSuggestions;
        }
    }

    private static final class RouteChoice {
        private final String routeId;
        private final String name;

        private RouteChoice(RouteDefinition route) {
            routeId = route.getId();
            name = route.getName();
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
