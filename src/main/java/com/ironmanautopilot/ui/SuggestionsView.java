package com.ironmanautopilot.ui;

import static com.ironmanautopilot.ui.SidebarStyle.*;
import static com.ironmanautopilot.ui.theme.OsrsTheme.*;

import com.ironmanautopilot.engine.SuggestionReadiness;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskTag;
import com.ironmanautopilot.ui.model.SuggestionCardViewModel;
import com.ironmanautopilot.ui.model.SuggestionsFilterState;
import com.ironmanautopilot.ui.model.SuggestionsViewModel;
import com.ironmanautopilot.ui.theme.OsrsDivider;
import com.ironmanautopilot.ui.theme.OsrsIcons;
import com.ironmanautopilot.ui.theme.OsrsShadowLabel;
import com.ironmanautopilot.ui.theme.OsrsStoneButton;
import com.ironmanautopilot.ui.theme.OsrsStoneButton.Variant;
import com.ironmanautopilot.ui.theme.OsrsTagBadge;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;

final class SuggestionsView extends JPanel {
    private static final SuggestionsFilterState DEFAULT_FILTERS = SuggestionsFilterState.builder().build();
    private static final float MOOD_BAR_FONT_SIZE = 12f;

    private final SidebarActions actions;
    private final Runnable filterChanged;
    private final Map<TaskTag, OsrsStoneButton> moodButtons = new EnumMap<>(TaskTag.class);
    private final OsrsStoneButton filterToggle;
    private final JPanel drawer = column();
    private final JComboBox<CategoryChoice> category = categoryCombo();
    private final JComboBox<DurationChoice> duration = new JComboBox<>(DurationChoice.values());
    private final OsrsStoneButton almostReady;
    private final JButton clearFilters;
    private final JPanel cards = column();
    private SuggestionsFilterState filters = DEFAULT_FILTERS;
    private SuggestionsViewModel renderedModel;
    private boolean renderedFiltered;
    private boolean syncingFilters;

    SuggestionsView(SidebarActions actions, Runnable filterChanged) {
        this.actions = actions;
        this.filterChanged = filterChanged;

        filterToggle = button("Filters", Variant.CHIP, this::toggleDrawer);
        filterToggle.setFont(smallFont().deriveFont(MOOD_BAR_FONT_SIZE));
        filterToggle.setHorizontalTextPosition(SwingConstants.LEFT);
        filterToggle.setIconTextGap(1);
        almostReady = button("Almost ready (1 away)", Variant.CHIP,
            () -> changeAlmostReady(!filters.isIncludeAlmostReady()));
        clearFilters = link("Clear filters", this::clearFilters);

        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setOpaque(false);
        setAlignmentX(Component.LEFT_ALIGNMENT);
        add(moodBar());
        add(Box.createVerticalStrut(ROW_GAP));
        add(buildDrawer());
        add(cards);
        syncControls();
    }

    SuggestionsFilterState getFilters() {
        return filters;
    }

    void setIncludeAlmostReady(boolean include) {
        setFilters(filters.withIncludeAlmostReady(include));
    }

    void update(SuggestionsViewModel model) {
        boolean filtered = hasFilters();
        if (model.equals(renderedModel) && renderedFiltered == filtered) {
            return;
        }

        renderedModel = model;
        renderedFiltered = filtered;
        cards.removeAll();

        if (model.getCards().isEmpty()) {
            cards.add(emptyCard(filtered, model.isAllCatalogTasksCompleted()));
        } else {
            for (SuggestionCardViewModel suggestion : model.getCards()) {
                cards.add(suggestionCard(suggestion));
                cards.add(Box.createVerticalStrut(ROW_GAP));
            }
        }

        cards.revalidate();
        cards.repaint();
    }

    private JPanel moodBar() {
        JPanel bar = row();
        addMood(bar, "Quick", TaskTag.QUICK_WIN);
        addMood(bar, "AFK", TaskTag.AFK);
        addMood(bar, "Active", TaskTag.ACTIVE);
        addMood(bar, "Milestone", TaskTag.MILESTONE);
        bar.add(Box.createHorizontalGlue());
        bar.add(filterToggle);
        return bar;
    }

    private void addMood(JPanel bar, String text, TaskTag tag) {
        OsrsStoneButton chip = button(text, Variant.CHIP, () -> toggleMood(tag));
        chip.setFont(smallFont().deriveFont(MOOD_BAR_FONT_SIZE));
        moodButtons.put(tag, chip);
        bar.add(chip);
        bar.add(Box.createHorizontalStrut(1));
    }

    private JPanel buildDrawer() {
        drawer.setOpaque(true);
        drawer.setBackground(STONE_DISCLOSURE);
        drawer.setBorder(new EmptyBorder(4, 4, 4, 4));
        drawer.setVisible(false);

        JPanel options = new JPanel(new GridLayout(1, 2, ICON_GAP, 0));
        options.setOpaque(false);
        options.setAlignmentX(Component.LEFT_ALIGNMENT);
        options.add(filterColumn("Category", category));
        options.add(filterColumn("Duration", duration));
        drawer.add(options);

        category.addActionListener(event -> {
            if (!syncingFilters) {
                CategoryChoice choice = (CategoryChoice) category.getSelectedItem();
                changeLocalFilters(filters.withCategory(choice.category));
            }
        });
        duration.addActionListener(event -> {
            if (!syncingFilters) {
                DurationChoice choice = (DurationChoice) duration.getSelectedItem();
                changeLocalFilters(filters.withMaxEstimatedMinutes(choice.minutes));
            }
        });

        JPanel toggles = row();
        toggles.add(almostReady);
        toggles.add(Box.createHorizontalGlue());
        toggles.add(clearFilters);
        drawer.add(Box.createVerticalStrut(ROW_GAP));
        drawer.add(toggles);
        return drawer;
    }

    private static JPanel filterColumn(String name, JComboBox<?> combo) {
        JPanel column = column();
        OsrsShadowLabel label = small(name, OSRS_MUTED);
        label.setLabelFor(combo);
        combo.getAccessibleContext().setAccessibleName(name);
        styleCombo(combo);

        column.add(label);
        column.add(combo);
        return column;
    }

    private static JComboBox<CategoryChoice> categoryCombo() {
        JComboBox<CategoryChoice> combo = new JComboBox<>();
        combo.addItem(new CategoryChoice(Optional.empty()));
        for (TaskCategory category : TaskCategory.values()) {
            combo.addItem(new CategoryChoice(Optional.of(category)));
        }
        return combo;
    }

    private void toggleMood(TaskTag tag) {
        Set<TaskTag> selected = new HashSet<>(filters.getSelectedTags());
        if (!selected.add(tag)) {
            selected.remove(tag);
        }

        changeLocalFilters(filters.withSelectedTags(selected));
    }

    private void toggleDrawer() {
        actions.clearUndo();
        drawer.setVisible(!drawer.isVisible());
        syncFilterToggle();
    }

    private void clearFilters() {
        if (filters.isIncludeAlmostReady() != DEFAULT_FILTERS.isIncludeAlmostReady()) {
            actions.run(actions -> actions.setIncludeAlmostReady(DEFAULT_FILTERS.isIncludeAlmostReady()));
        } else {
            actions.clearUndo();
        }

        setFilters(DEFAULT_FILTERS);
    }

    private void changeAlmostReady(boolean include) {
        actions.run(actions -> actions.setIncludeAlmostReady(include));
        setIncludeAlmostReady(include);
    }

    private void changeLocalFilters(SuggestionsFilterState nextFilters) {
        actions.clearUndo();
        setFilters(nextFilters);
    }

    private void setFilters(SuggestionsFilterState nextFilters) {
        if (!filters.equals(nextFilters)) {
            filters = nextFilters;
            syncControls();
            filterChanged.run();
        }
    }

    private boolean hasFilters() {
        return filters.hasAnyActiveFilter() || almostReadyChanged();
    }

    private boolean almostReadyChanged() {
        return filters.isIncludeAlmostReady() != DEFAULT_FILTERS.isIncludeAlmostReady();
    }

    private void syncControls() {
        syncingFilters = true;

        try {
            moodButtons.forEach((tag, button) -> button.setSelectedChip(filters.getSelectedTags().contains(tag)));
            for (int index = 0; index < category.getItemCount(); index++) {
                CategoryChoice choice = category.getItemAt(index);
                if (choice.category.equals(filters.getCategory())) {
                    category.setSelectedItem(choice);
                    break;
                }
            }
            for (DurationChoice choice : DurationChoice.values()) {
                if (choice.minutes.equals(filters.getMaxEstimatedMinutes())) {
                    duration.setSelectedItem(choice);
                }
            }
            almostReady.setSelectedChip(filters.isIncludeAlmostReady());
            clearFilters.setVisible(hasFilters());
            syncFilterToggle();
        } finally {
            syncingFilters = false;
        }
    }

    private void syncFilterToggle() {
        int count = filters.getActiveDrawerFilterCount() + (almostReadyChanged() ? 1 : 0);
        filterToggle.setText(count == 0 ? "Filters" : "Filters (" + count + ")");
        filterToggle.setIcon(chevron(drawer.isVisible(), count == 0 ? OSRS_MUTED : OSRS_AMBER));
        filterToggle.setSelectedChip(drawer.isVisible());
    }

    private JPanel suggestionCard(SuggestionCardViewModel suggestion) {
        JPanel card = column();
        stoneSurface(card);
        card.setToolTipText(suggestion.getScoreTooltip());

        boolean ready = suggestion.getReadiness() == SuggestionReadiness.READY_NOW;
        OsrsTagBadge badge = new OsrsTagBadge(
            ready ? "READY" : "1 AWAY", ready ? OsrsTagBadge.Variant.READY : OsrsTagBadge.Variant.AWAY);
        JPanel heading = line();
        OsrsShadowLabel title = label("", OSRS_ORANGE);
        title.setFont(boldFont());
        heading.add(wrapped(suggestion.getTitle(), title, CARD_WIDTH - badge.getPreferredSize().width - 6),
            BorderLayout.CENTER);
        heading.add(compactBadge(badge), BorderLayout.EAST);
        card.add(heading);
        card.add(Box.createVerticalStrut(ROW_GAP));
        card.add(meta(suggestion));
        suggestion.getMissingPrerequisiteText().ifPresent(text -> card.add(missingPrerequisite(text)));
        card.add(Box.createVerticalStrut(ROW_GAP));
        card.add(new OsrsDivider());
        card.add(suggestionActions(suggestion, ready));
        return card;
    }

    private static JPanel meta(SuggestionCardViewModel suggestion) {
        JPanel meta = line();
        OsrsTagBadge categoryBadge = categoryBadge(suggestion.getCategory());
        String time = "~" + suggestion.getEstimatedMinutes() + "m";
        String reason = suggestion.getReasonSummary();
        String summary = reason.isEmpty() ? time : time + " · " + reason;

        meta.add(compactBadge(categoryBadge), BorderLayout.WEST);
        meta.add(wrapped(summary, small("", OSRS_MUTED),
            CARD_WIDTH - categoryBadge.getPreferredSize().width - 6), BorderLayout.CENTER);
        return meta;
    }

    private static JPanel compactBadge(OsrsTagBadge badge) {
        JPanel holder = line();
        holder.add(badge, BorderLayout.NORTH);
        return holder;
    }

    private static JPanel missingPrerequisite(String text) {
        JPanel row = line();
        row.setBorder(new EmptyBorder(ROW_GAP, 0, 0, 0));
        row.add(icon(OsrsIcons.cross(OSRS_RED)), BorderLayout.WEST);
        row.add(wrapped(text, small("", OSRS_RED), CARD_WIDTH - 16), BorderLayout.CENTER);
        return row;
    }

    private JPanel suggestionActions(SuggestionCardViewModel suggestion, boolean ready) {
        JPanel row = row();
        row.setBorder(new EmptyBorder(3, 0, 0, 0));

        JButton focus = button(suggestion.isCurrentlyFocused() ? "Active" : ready ? "Start task" : "Pin task",
            ready && !suggestion.isCurrentlyFocused() ? Variant.GOLD : Variant.STONE,
            () -> actions.focus(suggestion.getTaskId()));
        focus.setEnabled(!suggestion.isCurrentlyFocused());
        row.add(focus);
        row.add(Box.createHorizontalGlue());
        row.add(button("Skip", Variant.STONE, () -> actions.skip(suggestion.getTaskId(), suggestion.getTitle())));
        return row;
    }

    private JPanel emptyCard(boolean filtered, boolean allCatalogTasksCompleted) {
        JPanel card = column();
        stoneSurface(card);
        String message = allCatalogTasksCompleted ? "All tasks completed!"
            : filtered ? "No tasks match these filters." : "No eligible suggestions right now.";
        card.add(wrapped(message, label("", OSRS_TEXT), CARD_WIDTH));

        if (filtered && !allCatalogTasksCompleted) {
            card.add(Box.createVerticalStrut(ROW_GAP));
            card.add(button("Clear filters", Variant.STONE, this::clearFilters));
        }

        return card;
    }

    private static final class CategoryChoice {
        private final Optional<TaskCategory> category;

        private CategoryChoice(Optional<TaskCategory> category) {
            this.category = category;
        }

        private static String labelFor(TaskCategory category) {
            switch (category) {
                case QUEST:
                    return "Quest";
                case SKILL:
                    return "Skill";
                case UNLOCK:
                    return "Unlock";
                case GATHER:
                    return "Gather";
                case SHOP:
                    return "Shop";
                default:
                    throw new IllegalArgumentException("Unsupported task category: " + category);
            }
        }

        @Override
        public String toString() {
            return category.map(CategoryChoice::labelFor).orElse("All types");
        }
    }

    private enum DurationChoice {
        ANY(),
        SHORT(15),
        HALF_HOUR(30),
        HOUR(60);

        private final Optional<Integer> minutes;

        DurationChoice() {
            minutes = Optional.empty();
        }

        DurationChoice(int minutes) {
            this.minutes = Optional.of(minutes);
        }

        @Override
        public String toString() {
            return minutes.map(value -> "≤ " + value + "m").orElse("Any time");
        }
    }
}
