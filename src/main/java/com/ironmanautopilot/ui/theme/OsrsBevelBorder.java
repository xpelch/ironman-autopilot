package com.ironmanautopilot.ui.theme;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Insets;
import java.util.Objects;
import javax.swing.border.AbstractBorder;

public final class OsrsBevelBorder extends AbstractBorder {
    private static final int BORDER_WIDTH = 2;

    public enum Mode {
        RAISED(true, true),
        SUNKEN(false, true),
        TAB_ACTIVE(true, false),
        TAB_INACTIVE(false, true);

        private final boolean raised;
        private final boolean bottomEdge;

        Mode(boolean raised, boolean bottomEdge) {
            this.raised = raised;
            this.bottomEdge = bottomEdge;
        }
    }

    private final Mode mode;
    private final Color highlight;

    public OsrsBevelBorder(Mode mode) {
        this(mode, OsrsTheme.BEVEL_LIGHT);
    }

    OsrsBevelBorder(Mode mode, Color highlight) {
        this.mode = Objects.requireNonNull(mode, "mode");
        this.highlight = Objects.requireNonNull(highlight, "highlight");
    }

    @Override
    public Insets getBorderInsets(Component component, Insets insets) {
        insets.set(BORDER_WIDTH, BORDER_WIDTH, mode.bottomEdge ? BORDER_WIDTH : 0, BORDER_WIDTH);
        return insets;
    }

    @Override
    public void paintBorder(Component component, Graphics graphics, int left, int top, int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }

        Graphics paint = graphics.create(left, top, width, height);
        try {
            paint.setColor(OsrsTheme.OUTLINE);
            paint.fillRect(0, 0, width, 1);
            paint.fillRect(0, 0, 1, height);
            paint.fillRect(width - 1, 0, 1, height);
            if (mode.bottomEdge) {
                paint.fillRect(0, height - 1, width, 1);
            }
            if (width <= BORDER_WIDTH || height <= BORDER_WIDTH) {
                return;
            }

            int sideHeight = height - (mode.bottomEdge ? BORDER_WIDTH : 1);
            paint.setColor(mode.raised ? highlight : OsrsTheme.BEVEL_DARK);
            paint.fillRect(1, 1, width - BORDER_WIDTH, 1);
            paint.fillRect(1, 1, 1, sideHeight);
            paint.setColor(mode.raised ? OsrsTheme.BEVEL_DARK : highlight);
            paint.fillRect(width - BORDER_WIDTH, 2, 1, sideHeight - 1);
            if (mode.bottomEdge) {
                paint.fillRect(1, height - BORDER_WIDTH, width - BORDER_WIDTH, 1);
            }
        } finally {
            paint.dispose();
        }
    }
}
