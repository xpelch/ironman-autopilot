package com.ironmanautopilot.ui.theme;

import java.awt.Dimension;
import java.awt.Graphics;
import javax.swing.JComponent;

public final class OsrsDivider extends JComponent {
    private static final int HEIGHT = 2;

    public OsrsDivider() {
        setMinimumSize(new Dimension(0, HEIGHT));
        setPreferredSize(new Dimension(1, HEIGHT));
        setMaximumSize(new Dimension(Integer.MAX_VALUE, HEIGHT));
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        graphics.setColor(OsrsTheme.DIVIDER_DARK);
        graphics.fillRect(0, 0, getWidth(), 1);
        graphics.setColor(OsrsTheme.DIVIDER_LIGHT);
        graphics.fillRect(0, 1, getWidth(), 1);
    }
}
