package com.ironmanautopilot.ui.theme;

import java.awt.Color;
import java.awt.Graphics;
import java.util.Objects;
import javax.swing.border.EmptyBorder;

public final class OsrsTagBadge extends OsrsShadowLabel {
    public enum Variant {
        STONE(OsrsTheme.STONE_BUTTON, OsrsTheme.OSRS_TEXT),
        READY(OsrsTheme.READY_BG, OsrsTheme.OSRS_GREEN),
        AWAY(OsrsTheme.AWAY_BG, OsrsTheme.OSRS_AMBER),
        QUEST_HELPER(OsrsTheme.QUEST_HELPER_BG, OsrsTheme.OSRS_QUEST_BLUE);

        private final Color surface;
        private final Color text;

        Variant(Color surface, Color text) {
            this.surface = surface;
            this.text = text;
        }
    }

    private final Color highlight;

    public OsrsTagBadge(String text, Variant variant) {
        super(text);
        Objects.requireNonNull(variant, "variant");
        highlight = variant == Variant.STONE ? OsrsTheme.BEVEL_LIGHT : variant.surface.brighter();

        setFont(OsrsTheme.smallFont());
        setBorder(new EmptyBorder(2, 4, 2, 4));
        setForeground(variant.text);
        setBackground(variant.surface);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        int width = getWidth();
        int height = getHeight();

        graphics.setColor(Color.BLACK);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(getBackground());
        graphics.fillRect(1, 1, width - 2, height - 2);
        graphics.setColor(highlight);
        graphics.fillRect(1, 1, width - 2, 1);
        graphics.fillRect(1, 1, 1, height - 2);
        super.paintComponent(graphics);
    }
}
