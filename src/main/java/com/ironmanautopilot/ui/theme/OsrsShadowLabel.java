package com.ironmanautopilot.ui.theme;

import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicGraphicsUtils;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

public class OsrsShadowLabel extends JLabel {
    private View textView;
    private View shadowView;

    public OsrsShadowLabel(String text) {
        this(text, null);
    }

    public OsrsShadowLabel(String text, Icon icon) {
        super(text, icon, LEADING);
        setFont(OsrsTheme.bodyFont());
        setForeground(OsrsTheme.OSRS_TEXT);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (isOpaque()) {
            graphics.setColor(getBackground());
            graphics.fillRect(0, 0, getWidth(), getHeight());
        }

        paintShadow(graphics);
        // ComponentUI.paint draws label content without the background fill performed by update.
        getUI().paint(graphics, this);
    }

    private void paintShadow(Graphics graphics) {
        String text = getText();

        if (text == null || text.isEmpty()) {
            return;
        }

        FontMetrics metrics = graphics.getFontMetrics(getFont());
        Insets insets = getInsets();
        Rectangle bounds = new Rectangle(
            insets.left,
            insets.top,
            getWidth() - insets.left - insets.right,
            getHeight() - insets.top - insets.bottom);
        Rectangle textBounds = new Rectangle();
        String displayed = SwingUtilities.layoutCompoundLabel(
            this,
            metrics,
            text,
            isEnabled() ? getIcon() : getDisabledIcon(),
            getVerticalAlignment(),
            getHorizontalAlignment(),
            getVerticalTextPosition(),
            getHorizontalTextPosition(),
            bounds,
            new Rectangle(),
            textBounds,
            getIconTextGap());

        Graphics shadow = graphics.create();
        try {
            shadow.setFont(getFont());
            shadow.setColor(OsrsTheme.TEXT_SHADOW);
            View html = (View) getClientProperty(BasicHTML.propertyKey);
            if (html == null) {
                BasicGraphicsUtils.drawStringUnderlineCharAt(
                    shadow,
                    displayed,
                    getDisplayedMnemonicIndex(),
                    textBounds.x + 1,
                    textBounds.y + metrics.getAscent() + 1);
            } else {
                paintHtmlShadow(shadow, textBounds, html);
            }
        } finally {
            shadow.dispose();
        }
    }

    private void paintHtmlShadow(Graphics shadow, Rectangle bounds, View html) {
        if (textView != html) {
            JLabel shadowLabel = new JLabel();
            shadowLabel.setFont(getFont());
            shadowLabel.setForeground(OsrsTheme.TEXT_SHADOW);
            shadowView = BasicHTML.createHTMLView(shadowLabel, getText());
            textView = html;
        }

        bounds.translate(1, 1);
        shadowView.paint(shadow, bounds);
    }
}
