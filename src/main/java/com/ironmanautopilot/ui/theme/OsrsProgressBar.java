package com.ironmanautopilot.ui.theme;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Insets;
import java.util.Objects;
import javax.swing.JComponent;

public final class OsrsProgressBar extends JComponent {
    private static final int HEIGHT = 8;
    private static final int MAX_PERCENT = 100;

    public enum Variant {
        ROUTE(OsrsTheme.ROUTE_FILL, OsrsTheme.ROUTE_FILL_HIGHLIGHT, OsrsTheme.ROUTE_FILL_SHADOW),
        SKILL(OsrsTheme.SKILL_FILL, OsrsTheme.SKILL_FILL_HIGHLIGHT, OsrsTheme.SKILL_FILL_SHADOW);

        private final Color fill;
        private final Color highlight;
        private final Color shadow;

        Variant(Color fill, Color highlight, Color shadow) {
            this.fill = fill;
            this.highlight = highlight;
            this.shadow = shadow;
        }
    }

    private final Variant variant;
    private int percent;

    public OsrsProgressBar(Variant variant) {
        this.variant = Objects.requireNonNull(variant, "variant");
        setBorder(new OsrsBevelBorder(OsrsBevelBorder.Mode.SUNKEN));
        setMinimumSize(new Dimension(0, HEIGHT));
        setPreferredSize(new Dimension(1, HEIGHT));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
    }

    public void setPercent(int percent) {
        int clamped = Math.max(0, Math.min(MAX_PERCENT, percent));

        if (this.percent != clamped) {
            this.percent = clamped;
            repaint();
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Insets insets = getInsets();
        int width = getWidth() - insets.left - insets.right;
        int height = getHeight() - insets.top - insets.bottom;
        int fillWidth = (int) ((long) width * percent / MAX_PERCENT);

        graphics.setColor(OsrsTheme.STONE_INSET);
        graphics.fillRect(insets.left, insets.top, width, height);

        if (fillWidth <= 0 || height <= 0) {
            return;
        }

        Graphics fill = graphics.create(insets.left, insets.top, fillWidth, height);
        try {
            fill.setColor(variant.fill);
            fill.fillRect(0, 0, fillWidth, height);
            fill.setColor(variant.highlight);
            fill.fillRect(0, 0, fillWidth, 1);
            fill.setColor(variant.shadow);
            if (height > 1) {
                fill.fillRect(0, height - 1, fillWidth, 1);
            }
        } finally {
            fill.dispose();
        }
    }
}
