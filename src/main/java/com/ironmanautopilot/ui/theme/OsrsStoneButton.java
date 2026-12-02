package com.ironmanautopilot.ui.theme;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.util.Objects;
import javax.swing.JButton;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;

public final class OsrsStoneButton extends JButton {
    private static final Border PADDING = new EmptyBorder(2, 5, 2, 5);
    private static final Border CHIP_PADDING = new EmptyBorder(2, 2, 2, 2);

    public enum Variant {
        STONE,
        GOLD,
        CHIP
    }

    private final Variant variant;
    private final Border raisedBorder;
    private final Border sunkenBorder;

    public OsrsStoneButton(String text, Variant variant) {
        super(text);
        this.variant = Objects.requireNonNull(variant, "variant");
        Color highlight = variant == Variant.GOLD ? OsrsTheme.STONE_BUTTON_GOLD_BEVEL : OsrsTheme.BEVEL_LIGHT;
        Border padding = variant == Variant.CHIP ? CHIP_PADDING : PADDING;
        raisedBorder = new CompoundBorder(new OsrsBevelBorder(OsrsBevelBorder.Mode.RAISED, highlight), padding);
        sunkenBorder = new CompoundBorder(new OsrsBevelBorder(OsrsBevelBorder.Mode.SUNKEN, highlight), padding);

        setFont(variant == Variant.CHIP ? OsrsTheme.smallFont() : OsrsTheme.boldFont());
        setBorder(raisedBorder);
        setOpaque(false);
        setContentAreaFilled(false);
        setRolloverEnabled(true);
        setFocusPainted(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        addChangeListener(event -> updateStyle());
        updateStyle();
    }

    public void setSelectedChip(boolean selected) {
        if (variant != Variant.CHIP) {
            throw new IllegalStateException("Only chip buttons can be selected");
        }

        setSelected(selected);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        graphics.setColor(getStoneColor());
        graphics.fillRect(0, 0, getWidth(), getHeight());
        super.paintComponent(graphics);

        if (isFocusOwner() && isEnabled() && getWidth() > 4 && getHeight() > 4) {
            graphics.setColor(OsrsTheme.OSRS_AMBER);
            graphics.drawRect(2, 2, getWidth() - 5, getHeight() - 5);
        }
    }

    private void updateStyle() {
        boolean selected = variant == Variant.CHIP && isSelected();
        boolean pressed = getModel().isPressed() && getModel().isArmed();
        Border border = isEnabled() && (selected || pressed) ? sunkenBorder : raisedBorder;

        if (getBorder() != border) {
            setBorder(border);
        }

        Color foreground = variant == Variant.GOLD || selected ? OsrsTheme.OSRS_YELLOW : OsrsTheme.OSRS_TEXT;
        setForeground(isEnabled() ? foreground : OsrsTheme.OSRS_MUTED);
    }

    private Color getStoneColor() {
        if (!isEnabled()) {
            return OsrsTheme.STONE_DISCLOSURE;
        }

        boolean hover = getModel().isRollover();

        switch (variant) {
            case STONE:
                return hover ? OsrsTheme.STONE_BUTTON_HOVER : OsrsTheme.STONE_BUTTON;
            case GOLD:
                return hover ? OsrsTheme.STONE_BUTTON_GOLD_HOVER : OsrsTheme.STONE_BUTTON_GOLD;
            case CHIP:
                if (isSelected()) {
                    return OsrsTheme.STONE_ACTIVE_ROW;
                }

                return hover ? OsrsTheme.STONE_BUTTON_HOVER : OsrsTheme.STONE_BUTTON;
            default:
                throw new IllegalArgumentException("Unsupported button variant: " + variant);
        }
    }
}
