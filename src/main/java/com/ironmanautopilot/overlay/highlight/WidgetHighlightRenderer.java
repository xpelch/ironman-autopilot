package com.ironmanautopilot.overlay.highlight;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.RoundRectangle2D;

final class WidgetHighlightRenderer {
    static final HighlightStyle TRAVEL_STYLE = new HighlightStyle(
        new Color(93, 220, 255, 255),
        new Color(93, 220, 255, 90),
        new Color(93, 220, 255, 42));
    static final HighlightStyle EXECUTE_STYLE = new HighlightStyle(
        new Color(255, 209, 102, 255),
        new Color(145, 232, 130, 90),
        new Color(255, 209, 102, 38));
    static final HighlightStyle DIALOG_STYLE = new HighlightStyle(
        new Color(255, 209, 102, 255),
        new Color(255, 185, 64, 95),
        new Color(255, 209, 102, 42));

    private static final Stroke GLOW_STROKE = new BasicStroke(3.0f);
    private static final Stroke BORDER_STROKE = new BasicStroke(1.5f);
    private static final float CORNER_ARC_DIAMETER = 6.0f;
    private static final int BOX_INSET = 1;
    private static final int CHEVRON_LEFT_OFFSET = 4;
    private static final int CHEVRON_WIDTH = 6;
    private static final int CHEVRON_HALF_HEIGHT = 4;

    private WidgetHighlightRenderer() {
    }

    static void drawGlowBox(Graphics2D graphics, Rectangle bounds, HighlightStyle style) {
        if (!hasPositiveArea(bounds)) {
            return;
        }

        Stroke previousStroke = graphics.getStroke();
        Color previousColor = graphics.getColor();
        Object previousAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);

        float boxX = bounds.x + BOX_INSET;
        float boxY = bounds.y + BOX_INSET;
        float boxWidth = Math.max(1.0f, bounds.width - (BOX_INSET * 2));
        float boxHeight = Math.max(1.0f, bounds.height - (BOX_INSET * 2));
        RoundRectangle2D.Float shape = new RoundRectangle2D.Float(
            boxX,
            boxY,
            boxWidth,
            boxHeight,
            CORNER_ARC_DIAMETER,
            CORNER_ARC_DIAMETER);

        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(style.fillColor);
            graphics.fill(shape);
            graphics.setStroke(GLOW_STROKE);
            graphics.setColor(style.glowColor);
            graphics.draw(shape);
            graphics.setStroke(BORDER_STROKE);
            graphics.setColor(style.borderColor);
            graphics.draw(shape);
        } finally {
            graphics.setStroke(previousStroke);
            graphics.setColor(previousColor);
            if (previousAntialias != null) {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, previousAntialias);
            }
        }
    }

    static void drawLeftChevron(Graphics2D graphics, Rectangle bounds, Color chevronColor) {
        if (!hasPositiveArea(bounds)) {
            return;
        }

        Color previousColor = graphics.getColor();
        Object previousAntialias = graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING);

        int tipBaseX = bounds.x + CHEVRON_LEFT_OFFSET;
        int centerY = bounds.y + (bounds.height / 2);
        Polygon chevron = new Polygon(
            new int[] {tipBaseX, tipBaseX + CHEVRON_WIDTH, tipBaseX},
            new int[] {centerY - CHEVRON_HALF_HEIGHT, centerY, centerY + CHEVRON_HALF_HEIGHT},
            3);

        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(chevronColor);
            graphics.fill(chevron);
        } finally {
            graphics.setColor(previousColor);
            if (previousAntialias != null) {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, previousAntialias);
            }
        }
    }

    static boolean hasPositiveArea(Rectangle bounds) {
        return bounds != null && bounds.width > 0 && bounds.height > 0;
    }

    static final class HighlightStyle {
        final Color borderColor;
        final Color glowColor;
        final Color fillColor;

        private HighlightStyle(Color borderColor, Color glowColor, Color fillColor) {
            this.borderColor = borderColor;
            this.glowColor = glowColor;
            this.fillColor = fillColor;
        }
    }
}
