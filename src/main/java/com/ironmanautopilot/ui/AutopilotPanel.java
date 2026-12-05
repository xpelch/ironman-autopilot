package com.ironmanautopilot.ui;

import static com.ironmanautopilot.ui.SidebarStyle.*;
import static com.ironmanautopilot.ui.theme.OsrsTheme.*;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.engine.RequirementEvaluator;
import com.ironmanautopilot.engine.SuggestionEngine;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import com.ironmanautopilot.ui.model.AutopilotPanelState;
import com.ironmanautopilot.ui.model.SuggestionsRequest;
import com.ironmanautopilot.ui.model.SuggestionsViewModel;
import com.ironmanautopilot.ui.model.UndoAction;
import com.ironmanautopilot.ui.theme.OsrsBevelBorder;
import com.ironmanautopilot.ui.theme.OsrsIcons;
import com.ironmanautopilot.ui.theme.OsrsShadowLabel;
import com.ironmanautopilot.ui.theme.OsrsStoneButton;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Rectangle;
import java.util.Objects;
import java.util.Optional;
import javax.swing.Box;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import net.runelite.client.ui.PluginPanel;

public final class AutopilotPanel extends PluginPanel {
    private static final int BODY_PADDING = 4;
    private static final int SCROLLBAR_THICKNESS = 12;
    private static final int SCROLL_STEP = 16;

    public enum Tab {
        AUTOPILOT,
        SUGGESTIONS
    }

    private final GuideCatalog catalog;
    private final RequirementEvaluator evaluator;
    private final SuggestionEngine suggestionEngine;
    private final SidebarActions actions;
    private final AutopilotRouteView routeView;
    private final SuggestionsView suggestionsView;
    private final JPanel loggedOut = loggedOutCard();
    private final JPanel syncing = syncingCard();
    private final OsrsShadowLabel headerBadge = small("", OSRS_TEXT);
    private final JToggleButton autopilotTab = new JToggleButton("Autopilot");
    private final JToggleButton suggestionsTab = new JToggleButton("Suggestions");
    private final JPanel guidanceStrip = strip(STONE_DISCLOSURE);
    private final OsrsShadowLabel guidanceText = small("", OSRS_TEXT);
    private final JButton guidanceToggle;
    private final JPanel bankSyncStrip = bankSyncStrip();
    private final JPanel undoStrip = strip(STONE_DISCLOSURE);
    private final OsrsShadowLabel undoText = small("", OSRS_TEXT);
    private final JPanel pinnedStrip;
    private final ScrollBody body = new ScrollBody();
    private final JScrollPane scroll = createScrollPane();
    private SessionViewSnapshot snapshot = new SessionViewSnapshot(
        SessionPhase.OFFLINE, Optional.empty(), AccountState.builder().build());
    private Optional<UndoAction> undo = Optional.empty();
    private Tab selectedTab = Tab.AUTOPILOT;

    public AutopilotPanel(GuideCatalog catalog, SuggestionEngine suggestionEngine, Controls controls) {
        super(false);
        requireEdt();
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.suggestionEngine = Objects.requireNonNull(suggestionEngine, "suggestionEngine");
        evaluator = new RequirementEvaluator(catalog);
        actions = new SidebarActions(controls.actions, this::setUndo, this::showAutopilotTab);
        guidanceToggle = button("Pause", OsrsStoneButton.Variant.CHIP,
            () -> actions.setGuidancePaused(!snapshot.isGuidancePaused()));
        routeView = new AutopilotRouteView(
            catalog.getAllRoutes(),
            new AutopilotRouteView.Controls(controls.sprites, actions, this::showSuggestionsTab));
        suggestionsView = new SuggestionsView(actions, this::refreshSuggestions);
        pinnedStrip = pinnedStrip();

        setLayout(new BorderLayout());
        setBorder(new EmptyBorder(0, 0, 0, 0));
        setBackground(STONE_BG);
        add(chrome(controls.sprites), BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        styleTab(autopilotTab, true);
        styleTab(suggestionsTab, false);
        updateState(snapshot);
    }

    public void updateState(SessionViewSnapshot snapshot) {
        requireEdt();

        if (!snapshot.isLoggedIn() || !this.snapshot.getActiveRouteId().equals(snapshot.getActiveRouteId())) {
            actions.clearUndo();
        }

        if (!snapshot.isLoggedIn() && this.snapshot.isLoggedIn()) {
            routeView.resetSessionView();
        }
        this.snapshot = snapshot;
        refreshBody();
    }

    public void setIncludeAlmostReady(boolean includeAlmostReady) {
        requireEdt();

        if (suggestionsView.getFilters().isIncludeAlmostReady() != includeAlmostReady) {
            actions.clearUndo();
            suggestionsView.setIncludeAlmostReady(includeAlmostReady);
        }
    }

    public Tab getSelectedTab() {
        return selectedTab;
    }

    public void showAutopilotTab() {
        showTab(Tab.AUTOPILOT);
    }

    public void showSuggestionsTab() {
        showTab(Tab.SUGGESTIONS);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(PANEL_WIDTH, super.getPreferredSize().height);
    }

    @Override
    public Dimension getMinimumSize() {
        return new Dimension(PANEL_WIDTH, super.getMinimumSize().height);
    }

    @Override
    protected JScrollPane getScrollPane() {
        return scroll;
    }

    private void showTab(Tab tab) {
        requireEdt();
        actions.clearUndo();
        selectedTab = tab;
        styleTab(autopilotTab, tab == Tab.AUTOPILOT);
        styleTab(suggestionsTab, tab == Tab.SUGGESTIONS);
        refreshBody();
    }

    private JPanel chrome(UiSpriteProvider sprites) {
        JPanel chrome = column();
        chrome.add(header(sprites));
        chrome.add(tabs());
        guidanceStrip.add(guidanceText, BorderLayout.CENTER);
        guidanceStrip.add(guidanceToggle, BorderLayout.EAST);
        chrome.add(guidanceStrip);
        chrome.add(bankSyncStrip);
        chrome.add(undoStrip);
        chrome.add(pinnedStrip);

        undoStrip.add(undoText, BorderLayout.CENTER);
        undoStrip.add(link("Undo", () -> undo.ifPresent(actions::undo)), BorderLayout.EAST);
        return chrome;
    }

    private JPanel header(UiSpriteProvider sprites) {
        JPanel header = line();
        header.setOpaque(true);
        header.setBackground(STONE_SURFACE);
        header.setBorder(new EmptyBorder(6, 6, 6, 6));

        OsrsShadowLabel title = label("Ironman Autopilot", OSRS_ORANGE);
        title.setFont(boldFont());
        title.setIcon(new ImageIcon(sprites.getPluginIcon()));
        title.setIconTextGap(ICON_GAP);

        headerBadge.setOpaque(true);
        headerBadge.setBackground(STONE_INSET);
        headerBadge.setHorizontalAlignment(SwingConstants.CENTER);
        headerBadge.setBorder(new CompoundBorder(
            new OsrsBevelBorder(OsrsBevelBorder.Mode.SUNKEN),
            new EmptyBorder(1, 4, 1, 4)));
        header.add(title, BorderLayout.CENTER);
        header.add(headerBadge, BorderLayout.EAST);
        return header;
    }

    private JPanel tabs() {
        JPanel tabs = new JPanel(new GridLayout(1, 2, 2, 0));
        tabs.setBackground(STONE_BG);
        tabs.setAlignmentX(Component.LEFT_ALIGNMENT);

        ButtonGroup group = new ButtonGroup();
        group.add(autopilotTab);
        group.add(suggestionsTab);
        addTab(tabs, autopilotTab, this::showAutopilotTab);
        addTab(tabs, suggestionsTab, this::showSuggestionsTab);
        return tabs;
    }

    private static void addTab(JPanel strip, JToggleButton tab, Runnable selected) {
        tab.setUI(new BasicButtonUI());
        tab.setFont(boldFont());
        tab.setOpaque(true);
        tab.addActionListener(event -> selected.run());
        strip.add(tab);
    }

    private static void styleTab(JToggleButton tab, boolean selected) {
        tab.setSelected(selected);
        tab.setForeground(selected ? OSRS_ORANGE : OSRS_TEXT);
        tab.setBackground(selected ? STONE_TAB_ACTIVE : STONE_TAB_INACTIVE);
        tab.setBorder(new CompoundBorder(
            new OsrsBevelBorder(selected ? OsrsBevelBorder.Mode.TAB_ACTIVE : OsrsBevelBorder.Mode.TAB_INACTIVE),
            new EmptyBorder(3, 3, 3, 3)));
    }

    private static JPanel bankSyncStrip() {
        JPanel strip = strip(BANK_SYNC_BG);
        OsrsShadowLabel prompt = small("Open bank once to sync", OSRS_AMBER);
        prompt.setIcon(OsrsIcons.warning(OSRS_AMBER));
        prompt.setIconTextGap(ICON_GAP);
        strip.add(prompt, BorderLayout.CENTER);
        return strip;
    }

    private JPanel pinnedStrip() {
        JPanel strip = strip(STONE_UP_NEXT);
        strip.add(small("Pinned from Suggestions", OSRS_TEXT), BorderLayout.CENTER);
        strip.add(link("Return", () -> actions.run(AutopilotPanelActions::clearFocusedTask)), BorderLayout.EAST);
        return strip;
    }

    private static JPanel strip(Color background) {
        JPanel strip = line();
        strip.setOpaque(true);
        strip.setBackground(background);
        strip.setBorder(new EmptyBorder(2, 6, 2, 6));
        return strip;
    }

    private static JPanel loggedOutCard() {
        JPanel card = column();
        stoneSurface(card);
        OsrsShadowLabel heading = label("Log in to Old School RuneScape", OSRS_ORANGE);
        heading.setFont(boldFont());
        heading.setAlignmentX(Component.CENTER_ALIGNMENT);
        heading.setHorizontalAlignment(SwingConstants.CENTER);
        OsrsShadowLabel explanation = small("Levels, quests, and items sync automatically.", OSRS_MUTED);
        explanation.setAlignmentX(Component.CENTER_ALIGNMENT);
        explanation.setHorizontalAlignment(SwingConstants.CENTER);

        card.add(Box.createVerticalStrut(4));
        card.add(wrapped(heading.getText(), heading, CARD_WIDTH - 2));
        card.add(Box.createVerticalStrut(ROW_GAP));
        card.add(wrapped(explanation.getText(), explanation, CARD_WIDTH - 2));
        card.add(Box.createVerticalStrut(4));
        return card;
    }

    private void setUndo(Optional<UndoAction> nextUndo) {
        undo = nextUndo;
        nextUndo.ifPresent(action -> wrapped(action.getBannerText(), undoText, BODY_WIDTH - 30));
        undoStrip.setVisible(nextUndo.isPresent());
    }

    private static JPanel syncingCard() {
        JPanel card = column();
        stoneSurface(card);
        card.add(label("Syncing account...", OSRS_TEXT));
        return card;
    }

    private void refreshBody() {
        refreshGuidanceStrip();
        boolean autopilot = selectedTab == Tab.AUTOPILOT;
        boolean synced = snapshot.isAccountSynced();
        boolean showingFocusedTask = synced && autopilot && snapshot.isUsingFocusedTask();
        bankSyncStrip.setVisible(synced && !snapshot.isBankSynced());
        pinnedStrip.setVisible(showingFocusedTask);

        if (!snapshot.isLoggedIn()) {
            headerBadge.setText("Offline");
            showBody(loggedOut);
        } else if (!synced) {
            headerBadge.setText("Syncing");
            showBody(syncing);
        } else if (autopilot) {
            AutopilotPanelState state = AutopilotPanelState.from(catalog, evaluator, snapshot);
            headerBadge.setText(showingFocusedTask ? "Focus" : state.getCompletedCount()
                + " / " + state.getTotalCount());
            routeView.update(state);
            showBody(routeView);
        } else {
            refreshSuggestions();
            showBody(suggestionsView);
        }
    }

    private void refreshGuidanceStrip() {
        boolean paused = snapshot.isGuidancePaused();
        guidanceStrip.setVisible(snapshot.isLoggedIn());
        guidanceStrip.setBackground(paused ? STONE_DISCLOSURE : STONE_SURFACE);
        guidanceText.setText(paused ? "Overlays paused" : "Overlays active");
        guidanceText.setForeground(paused ? OSRS_AMBER : OSRS_MUTED);
        guidanceToggle.setText(paused ? "Resume" : "Pause");
    }

    private void refreshSuggestions() {
        if (!snapshot.isAccountSynced() || selectedTab != Tab.SUGGESTIONS) {
            return;
        }

        SuggestionsViewModel suggestions = SuggestionsViewModel.from(
            catalog,
            suggestionEngine,
            new SuggestionsRequest(snapshot, suggestionsView.getFilters()));
        suggestionsView.update(suggestions);
        headerBadge.setText(suggestions.getReadyCount() + " ready");
    }

    private void showBody(JPanel content) {
        if (content.getParent() == body) {
            return;
        }

        body.removeAll();
        body.add(content, BorderLayout.NORTH);
        scroll.getVerticalScrollBar().setValue(0);
        body.revalidate();
        body.repaint();
    }

    private JScrollPane createScrollPane() {
        JScrollPane pane = new JScrollPane(body,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        pane.setBorder(new EmptyBorder(0, 0, 0, 0));
        pane.setViewportBorder(null);
        pane.getViewport().setBackground(STONE_BG);
        pane.getVerticalScrollBar().setUI(new BasicScrollBarUI() {
            @Override
            protected void configureScrollBarColors() {
                trackColor = STONE_INSET;
                thumbColor = STONE_BUTTON;
                thumbHighlightColor = BEVEL_LIGHT;
                thumbDarkShadowColor = OUTLINE;
                thumbLightShadowColor = DIVIDER_LIGHT;
            }

            @Override
            protected JButton createDecreaseButton(int orientation) {
                return hiddenScrollButton();
            }

            @Override
            protected JButton createIncreaseButton(int orientation) {
                return hiddenScrollButton();
            }
        });
        pane.getVerticalScrollBar().setPreferredSize(new Dimension(SCROLLBAR_THICKNESS, 0));
        return pane;
    }

    private static JButton hiddenScrollButton() {
        JButton button = new JButton();
        Dimension empty = new Dimension(0, 0);
        button.setPreferredSize(empty);
        button.setMinimumSize(empty);
        button.setMaximumSize(empty);
        return button;
    }

    private static void requireEdt() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("The sidebar must be updated on the Swing event dispatch thread");
        }
    }

    public static final class Controls {
        private final UiSpriteProvider sprites;
        private final AutopilotPanelActions actions;

        public Controls(UiSpriteProvider sprites, AutopilotPanelActions actions) {
            this.sprites = Objects.requireNonNull(sprites, "sprites");
            this.actions = Objects.requireNonNull(actions, "actions");
        }
    }

    private static final class ScrollBody extends JPanel implements Scrollable {
        private ScrollBody() {
            super(new BorderLayout());
            setBackground(STONE_BG);
            setBorder(new EmptyBorder(BODY_PADDING, BODY_PADDING, BODY_PADDING, BODY_PADDING));
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
            return SCROLL_STEP;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
            return Math.max(SCROLL_STEP, visible.height - SCROLL_STEP);
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }
}
