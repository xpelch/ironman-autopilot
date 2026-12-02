package com.ironmanautopilot.ui;

import static com.ironmanautopilot.ui.theme.OsrsTheme.*;

import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.ui.theme.OsrsBevelBorder;
import com.ironmanautopilot.ui.theme.OsrsIcons;
import com.ironmanautopilot.ui.theme.OsrsShadowLabel;
import com.ironmanautopilot.ui.theme.OsrsStoneButton;
import com.ironmanautopilot.ui.theme.OsrsTagBadge;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.font.TextAttribute;
import java.util.Map;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicComboBoxUI;

final class SidebarStyle {
    static final int BODY_WIDTH = 205;
    static final int CARD_WIDTH = BODY_WIDTH - 12;
    static final int ICON_GAP = 4;
    static final int ROW_GAP = 3;

    private SidebarStyle() {
    }

    static JPanel column() {
        JPanel column = new JPanel();
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
        column.setOpaque(false);
        column.setAlignmentX(Component.LEFT_ALIGNMENT);
        return column;
    }

    static JPanel row() {
        JPanel row = new JPanel();
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    static JPanel line() {
        JPanel row = new JPanel(new BorderLayout(ICON_GAP, 0));
        row.setOpaque(false);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    static void stoneSurface(JPanel panel) {
        panel.setOpaque(true);
        panel.setBackground(STONE_SURFACE);
        panel.setBorder(new CompoundBorder(
            new OsrsBevelBorder(OsrsBevelBorder.Mode.RAISED),
            new EmptyBorder(4, 4, 4, 4)));
    }

    static OsrsShadowLabel label(String text, Color color) {
        OsrsShadowLabel label = new OsrsShadowLabel("");
        label.putClientProperty("html.disable", true);
        label.setText(text);
        label.setForeground(color);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    static OsrsShadowLabel small(String text, Color color) {
        OsrsShadowLabel label = label(text, color);
        label.setFont(smallFont());
        return label;
    }

    static OsrsShadowLabel wrapped(String text, OsrsShadowLabel label, int width) {
        label.putClientProperty("html.disable", true);
        label.setText(text);
        if (text.indexOf('\n') >= 0 || label.getPreferredSize().width > width) {
            label.putClientProperty("html.disable", false);
            label.setText(HtmlText.wrap(text, width, label.getFontMetrics(label.getFont())));
        }

        return label;
    }

    static OsrsTagBadge categoryBadge(TaskCategory category) {
        return new OsrsTagBadge(category.name(), OsrsTagBadge.Variant.STONE);
    }

    static Icon chevron(boolean expanded, Color color) {
        return expanded ? OsrsIcons.chevronDown(color) : OsrsIcons.chevronRight(color);
    }

    static JLabel icon(Icon icon) {
        return new JLabel(icon);
    }

    static void compactIcon(JLabel label, int width) {
        Dimension size = new Dimension(width, 14);
        label.setMinimumSize(size);
        label.setPreferredSize(size);
        label.setMaximumSize(size);
        label.setHorizontalAlignment(SwingConstants.CENTER);
    }

    static OsrsStoneButton button(String text, OsrsStoneButton.Variant variant, Runnable clicked) {
        OsrsStoneButton button = new OsrsStoneButton(text, variant);
        button.addActionListener(event -> clicked.run());
        return button;
    }

    static JButton link(String text, Runnable clicked) {
        JButton button = new JButton(text);
        button.setUI(new BasicButtonUI());
        button.setFont(smallFont().deriveFont(Map.of(TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON)));
        button.setForeground(OSRS_YELLOW);
        button.setBorder(new EmptyBorder(2, 2, 2, 2));
        button.setContentAreaFilled(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(event -> clicked.run());
        return button;
    }

    static JButton disclosure(String text, Icon leading, JComponent trailing) {
        JButton button = new JButton() {
            @Override
            public Dimension getMaximumSize() {
                return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
            }

            @Override
            public void doLayout() {
                int width = trailing.getPreferredSize().width;
                trailing.setBounds(getWidth() - width - 4, 0, width, getHeight());
                trailing.doLayout();
            }
        };
        button.setUI(new BasicButtonUI());
        button.setText(text);
        button.setFont(smallFont());
        button.setIcon(leading);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setIconTextGap(ICON_GAP);
        button.setForeground(OSRS_GREEN);
        button.setBackground(STONE_DISCLOSURE);
        // The trailing control occupies the same row as the button text.
        button.setBorder(new EmptyBorder(3, 4, 3, 8 + trailing.getPreferredSize().width));
        button.add(trailing);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        return button;
    }

    static void styleCombo(JComboBox<?> combo) {
        combo.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton arrow = new JButton(OsrsIcons.chevronDown(OSRS_MUTED));
                arrow.setUI(new BasicButtonUI());
                arrow.setBorder(new EmptyBorder(0, 2, 0, 2));
                arrow.setBackground(STONE_INSET);
                return arrow;
            }
        });
        combo.setFont(smallFont());
        combo.setBackground(STONE_INSET);
        combo.setForeground(OSRS_TEXT);
        combo.setBorder(new OsrsBevelBorder(OsrsBevelBorder.Mode.SUNKEN));
        combo.setAlignmentX(Component.LEFT_ALIGNMENT);
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(
                JList<?> list, Object value, int index, boolean selected, boolean hasFocus) {
                super.getListCellRendererComponent(list, "", index, selected, hasFocus);
                putClientProperty("html.disable", true);
                setText(value == null ? "" : value.toString());
                setFont(smallFont());
                setForeground(selected ? OSRS_YELLOW : OSRS_TEXT);
                setBackground(selected ? STONE_ACTIVE_ROW : STONE_INSET);
                return this;
            }
        });
    }
}
