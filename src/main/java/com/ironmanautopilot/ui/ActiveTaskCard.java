package com.ironmanautopilot.ui;

import static com.ironmanautopilot.ui.SidebarStyle.*;
import static com.ironmanautopilot.ui.theme.OsrsTheme.*;

import com.ironmanautopilot.ui.model.ActiveTaskViewModel;
import com.ironmanautopilot.ui.model.ItemChecklistRow;
import com.ironmanautopilot.ui.model.PrerequisiteRow;
import com.ironmanautopilot.engine.QuestHandoffMode;
import com.ironmanautopilot.ui.model.SkillProgressViewModel;
import com.ironmanautopilot.ui.model.StepRowStatus;
import com.ironmanautopilot.ui.model.StepRowViewModel;
import com.ironmanautopilot.ui.model.UpNextViewModel;
import com.ironmanautopilot.ui.theme.OsrsDivider;
import com.ironmanautopilot.ui.theme.OsrsIcons;
import com.ironmanautopilot.ui.theme.OsrsProgressBar;
import com.ironmanautopilot.ui.theme.OsrsShadowLabel;
import com.ironmanautopilot.ui.theme.OsrsStoneButton.Variant;
import com.ironmanautopilot.ui.theme.OsrsTagBadge;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.util.Optional;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

final class ActiveTaskCard extends JPanel {
    private static final int COLLAPSIBLE_STEP_COUNT = 4;
    private static final int STEP_INDENT = 16;

    private final UiSpriteProvider sprites;
    private final SidebarActions actions;
    private Optional<ActiveTaskViewModel> task = Optional.empty();
    private boolean stepsExpanded = true;
    private boolean itemsExpanded;
    private boolean prerequisitesExpanded;

    ActiveTaskCard(UiSpriteProvider sprites, SidebarActions actions) {
        this.sprites = sprites;
        this.actions = actions;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setAlignmentX(Component.LEFT_ALIGNMENT);
        stoneSurface(this);
    }

    void update(Optional<ActiveTaskViewModel> nextTask) {
        if (task.equals(nextTask)) {
            return;
        }

        if (!task.map(ActiveTaskViewModel::getTaskId).equals(nextTask.map(ActiveTaskViewModel::getTaskId))) {
            stepsExpanded = true;
            itemsExpanded = false;
            prerequisitesExpanded = false;
        }

        task = nextTask;
        render();
    }

    private void render() {
        removeAll();
        task.ifPresent(this::renderTask);
        revalidate();
        repaint();
    }

    private void renderTask(ActiveTaskViewModel task) {
        add(header(task));
        add(new OsrsDivider());
        add(steps(task));

        if (!task.getItems().isEmpty()) {
            add(new OsrsDivider());
            add(items(task));
        }

        if (!task.getPrerequisites().isEmpty()) {
            add(new OsrsDivider());
            add(prerequisites(task));
        }

        add(new OsrsDivider());
        add(actionBar(task));
        task.getUpNext().ifPresent(next -> {
            add(new OsrsDivider());
            add(upNext(next));
        });
    }

    private JPanel header(ActiveTaskViewModel task) {
        JPanel header = column();
        OsrsShadowLabel title = label("", OSRS_ORANGE);
        title.setFont(boldFont());
        header.add(wrapped(task.getTitle(), title, CARD_WIDTH - 2));

        JPanel meta = row();
        meta.add(categoryBadge(task.getCategory()));
        meta.add(Box.createHorizontalStrut(ICON_GAP));
        meta.add(small("~" + task.getEstimatedMinutes() + "m · "
            + task.getCompletedStepCount() + "/" + task.getTotalStepCount() + " steps", OSRS_MUTED));
        header.add(Box.createVerticalStrut(ROW_GAP));
        header.add(meta);
        if (task.isQuestHelperHandoff()) {
            header.add(Box.createVerticalStrut(ROW_GAP));
            header.add(new OsrsTagBadge("QUEST HELPER", OsrsTagBadge.Variant.QUEST_HELPER));
        }
        task.getSummary().ifPresent(summary -> {
            header.add(Box.createVerticalStrut(ROW_GAP));
            header.add(wrapped(summary, small("", OSRS_TEXT), CARD_WIDTH - 2));
        });
        task.getWikiUrl().ifPresent(url -> {
            JButton wiki = link("Wiki", () -> actions.openWiki(url));
            wiki.setAlignmentX(Component.LEFT_ALIGNMENT);
            header.add(wiki);
        });
        header.add(Box.createVerticalStrut(ROW_GAP));
        return header;
    }

    private JPanel steps(ActiveTaskViewModel task) {
        JPanel section = column();
        section.setBorder(new EmptyBorder(ROW_GAP, 0, ROW_GAP, 0));

        if (task.getSteps().size() > COLLAPSIBLE_STEP_COUNT) {
            JButton toggle = toggle("Steps", null, stepsExpanded);
            toggle.addActionListener(event -> {
                stepsExpanded = !stepsExpanded;
                onDisclosureChanged();
            });
            section.add(toggle);
        }

        if (stepsExpanded) {
            task.getSteps().forEach(step -> section.add(stepRow(step)));
        }

        if (task.isAllStepsDone()) {
            String instructions = task.isRepeatable() ? "Waiting for in-game completion."
                : "All steps done — mark task complete.";
            section.add(wrapped(instructions, small("", OSRS_GREEN), CARD_WIDTH - 2));
        }

        return section;
    }

    private JPanel stepRow(StepRowViewModel step) {
        JPanel row = column();
        row.setBorder(new EmptyBorder(2, 2, 2, 2));
        StepRowStatus status = step.getStatus();
        row.add(stepDescription(step));

        if (status == StepRowStatus.CURRENT) {
            row.setOpaque(true);
            row.setBackground(STONE_ACTIVE_ROW);
            step.getSkillProgress().ifPresent(progress -> row.add(skillProgress(progress)));

            step.getLocationHint().ifPresent(hint -> row.add(stepNote(hint, OSRS_QUEST_BLUE)));
            step.getTips().forEach(tip -> row.add(stepNote("• " + tip, OSRS_TEXT)));

            if (step.isQuestHelperHandoff()) {
                row.add(questNote(step.getQuestHandoffMode()));
            }

            for (String hint : step.getDialogHints()) {
                row.add(stepNote(hint, OSRS_TEXT));
            }
        }

        return row;
    }

    private JPanel stepDescription(StepRowViewModel step) {
        OsrsShadowLabel text;
        Icon icon;

        switch (step.getStatus()) {
            case DONE:
                text = label("", OSRS_GREEN);
                icon = OsrsIcons.check(OSRS_GREEN);
                break;
            case CURRENT:
                text = label("", OSRS_YELLOW);
                text.setFont(boldFont());
                icon = OsrsIcons.arrowRight(OSRS_YELLOW);
                break;
            case UPCOMING:
                text = label("", OSRS_MUTED);
                icon = OsrsIcons.bulletSquare(OSRS_MUTED);
                break;
            default:
                throw new IllegalArgumentException("Unsupported step status: " + step.getStatus());
        }

        JPanel row = line();
        row.add(icon(icon), BorderLayout.WEST);
        row.add(wrapped(step.getDescription(), text, CARD_WIDTH - STEP_INDENT - 4), BorderLayout.CENTER);
        return row;
    }

    private JPanel skillProgress(SkillProgressViewModel progress) {
        JPanel section = column();
        section.setBorder(new EmptyBorder(1, STEP_INDENT, 2, 2));

        JPanel caption = line();
        sprites.getSkillIcon(progress.getSkill()).ifPresent(sprite -> caption.add(icon(sprite), BorderLayout.WEST));
        caption.add(small(progress.getSkillName(), OSRS_TEXT), BorderLayout.CENTER);
        caption.add(small(progress.getLabel(), OSRS_AMBER), BorderLayout.EAST);

        OsrsProgressBar bar = new OsrsProgressBar(OsrsProgressBar.Variant.SKILL);
        bar.setPercent(progress.getPercent());
        section.add(caption);
        section.add(bar);
        return section;
    }

    private static OsrsShadowLabel stepNote(String note, Color color) {
        OsrsShadowLabel text = wrapped(note, small("", color), CARD_WIDTH - STEP_INDENT - 6);
        text.setBorder(new EmptyBorder(1, STEP_INDENT, 1, 0));
        return text;
    }

    private JPanel questNote(QuestHandoffMode mode) {
        JPanel row = line();
        row.setBorder(new EmptyBorder(1, STEP_INDENT, 1, 0));
        JLabel sprite = new JLabel();
        compactIcon(sprite, 14);
        sprites.applyQuestIcon(sprite);
        row.add(sprite, BorderLayout.WEST);
        row.add(wrapped(
            mode == QuestHandoffMode.GO_TO_START ? "Head to the quest start, then follow in Quest Helper."
                : "Follow in Quest Helper — auto-completes on finish.",
            small("", OSRS_QUEST_BLUE),
            CARD_WIDTH - STEP_INDENT - 22), BorderLayout.CENTER);
        return row;
    }

    private JPanel items(ActiveTaskViewModel task) {
        JPanel section = column();
        section.setBorder(new EmptyBorder(ROW_GAP, 0, ROW_GAP, 0));

        if (task.isAllItemsReady()) {
            int count = task.getItems().size();
            JButton toggle = toggle("All items ready (" + count + "/" + count + ")",
                OsrsIcons.check(OSRS_GREEN), itemsExpanded);
            toggle.addActionListener(event -> {
                itemsExpanded = !itemsExpanded;
                onDisclosureChanged();
            });
            section.add(toggle);
        }

        if (!task.isAllItemsReady() || itemsExpanded) {
            task.getItems().forEach(item -> section.add(itemRow(item)));
        }

        return section;
    }

    private JPanel itemRow(ItemChecklistRow item) {
        JPanel row = line();
        JLabel sprite = new JLabel();
        compactIcon(sprite, 16);
        sprites.applyItemIcon(sprite, item.getItemId(), item.getRequiredQuantity());

        OsrsShadowLabel status = small(item.getStatusSummary(), itemColor(item));
        int nameWidth = CARD_WIDTH - 16 - 2 * ICON_GAP - status.getPreferredSize().width - 2;
        row.add(sprite, BorderLayout.WEST);
        row.add(wrapped(item.getLabel(), small("", OSRS_TEXT), nameWidth), BorderLayout.CENTER);
        row.add(status, BorderLayout.EAST);
        return row;
    }

    private static Color itemColor(ItemChecklistRow item) {
        switch (item.getStatus()) {
            case ON_PERSON:
                return OSRS_GREEN;
            case IN_BANK:
                return OSRS_AMBER;
            case MISSING:
                return OSRS_RED;
            default:
                throw new IllegalArgumentException("Unsupported item status: " + item.getStatus());
        }
    }

    private JPanel prerequisites(ActiveTaskViewModel task) {
        JPanel section = column();
        section.setBorder(new EmptyBorder(ROW_GAP, 0, ROW_GAP, 0));

        if (task.isAllPrerequisitesMet()) {
            int count = task.getPrerequisites().size();
            JButton toggle = toggle(count + "/" + count + " prerequisites met",
                OsrsIcons.check(OSRS_GREEN), prerequisitesExpanded);
            toggle.addActionListener(event -> {
                prerequisitesExpanded = !prerequisitesExpanded;
                onDisclosureChanged();
            });
            section.add(toggle);
        }

        if (!task.isAllPrerequisitesMet() || prerequisitesExpanded) {
            task.getPrerequisites().forEach(prerequisite -> section.add(prerequisiteRow(prerequisite)));
        }

        return section;
    }

    private JPanel prerequisiteRow(PrerequisiteRow prerequisite) {
        JPanel icons = row();
        Color color = prerequisite.isSatisfied() ? OSRS_GREEN : OSRS_RED;
        icons.add(icon(prerequisite.isSatisfied() ? OsrsIcons.check(color) : OsrsIcons.cross(color)));
        prerequisite.getSkillIcon().flatMap(sprites::getSkillIcon).ifPresent(sprite -> {
            icons.add(Box.createHorizontalStrut(ROW_GAP));
            icons.add(icon(sprite));
        });

        JPanel row = line();
        row.add(icons, BorderLayout.WEST);
        row.add(wrapped(prerequisite.getText(), small("", color),
            CARD_WIDTH - icons.getPreferredSize().width - ICON_GAP - 2), BorderLayout.CENTER);
        return row;
    }

    private static JButton toggle(String text, Icon leading, boolean expanded) {
        OsrsShadowLabel title = small(text, leading == null ? OSRS_TEXT : OSRS_GREEN);
        title.setIcon(leading);
        title.setIconTextGap(ICON_GAP);
        JButton button = disclosure(title, icon(chevron(expanded, OSRS_MUTED)));
        button.getAccessibleContext().setAccessibleName(text);
        return button;
    }

    private void onDisclosureChanged() {
        actions.clearUndo();
        render();
    }

    private JPanel actionBar(ActiveTaskViewModel task) {
        JPanel bar = row();
        bar.setBorder(new EmptyBorder(4, 0, 4, 0));
        Runnable complete = () -> actions.complete(task.getTaskId(), task.getTitle());

        if (task.isCanAdvanceStep()) {
            bar.add(button("Next step", Variant.GOLD,
                () -> actions.run(actions -> actions.advanceStep(task.getTaskId(), task.getActiveStepIndex()))));
            if (!task.isRepeatable()) {
                bar.add(Box.createHorizontalStrut(ROW_GAP));
                bar.add(button("Done", Variant.STONE, complete));
            }
        } else if (!task.isRepeatable()) {
            bar.add(button("Complete", Variant.GOLD, complete));
        }

        bar.add(Box.createHorizontalGlue());
        bar.add(button("Skip", Variant.STONE, () -> actions.skip(task.getTaskId(), task.getTitle())));
        if (task.isCanRewindSteps()) {
            JButton rewind = button("", Variant.CHIP,
                () -> actions.run(actions -> actions.rewindSteps(task.getTaskId())));
            rewind.setIcon(OsrsIcons.rewind(OSRS_TEXT));
            rewind.setToolTipText("Rewind steps");
            rewind.getAccessibleContext().setAccessibleName("Rewind steps");
            bar.add(Box.createHorizontalStrut(ROW_GAP));
            bar.add(rewind);
        }

        return bar;
    }

    private static JPanel upNext(UpNextViewModel next) {
        JPanel footer = line();
        footer.setOpaque(true);
        footer.setBackground(STONE_UP_NEXT);
        footer.setBorder(new EmptyBorder(3, 3, 3, 3));

        OsrsShadowLabel duration = small("~" + next.getEstimatedMinutes() + "m", OSRS_MUTED);
        String caption = "Up next: " + next.getTitle();
        OsrsShadowLabel title = wrapped(caption, small("", OSRS_MUTED),
            CARD_WIDTH - duration.getPreferredSize().width - ICON_GAP - 6);
        title.setToolTipText(HtmlText.wrap(caption, CARD_WIDTH, title.getFontMetrics(title.getFont())));
        footer.add(title, BorderLayout.CENTER);
        footer.add(duration, BorderLayout.EAST);
        return footer;
    }
}
