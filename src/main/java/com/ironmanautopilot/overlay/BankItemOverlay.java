package com.ironmanautopilot.overlay;

import com.google.inject.Inject;
import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.MissingItem;
import com.ironmanautopilot.state.AutopilotSession;
import com.ironmanautopilot.state.SessionViewSnapshot;

import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;

public final class BankItemOverlay extends WidgetItemOverlay {
    private static final Color HIGHLIGHT_COLOR = new Color(255, 209, 102);
    private static final int LABEL_INSET = 2;
    private static final int LABEL_BOTTOM_INSET = 2;
    private static final int MAX_LABEL_LENGTH = 11;

    private final AutopilotSession session;
    private final char[] quantityLabel = new char[MAX_LABEL_LENGTH];

    @Inject
    public BankItemOverlay(AutopilotSession session) {
        this.session = session;
        showOnBank();
    }

    @Override
    public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem) {
        SessionViewSnapshot view = session.getViewSnapshot();
        if (view.isGuidancePaused()) {
            return;
        }

        AutopilotSnapshot snapshot = view.getAutopilotSnapshot().orElse(null);

        if (snapshot == null) {
            return;
        }

        MissingItem missing = snapshot.findMissingItem(widgetItem.getId()).orElse(null);

        if (missing == null) {
            return;
        }

        Rectangle bounds = widgetItem.getCanvasBounds();

        if (bounds != null) {
            renderHighlight(graphics, bounds, missing.getMissingQuantity());
        }
    }

    private void renderHighlight(Graphics2D graphics, Rectangle bounds, int missingQuantity) {
        int labelStart = writeQuantityLabel(missingQuantity);
        int labelLength = quantityLabel.length - labelStart;

        graphics.setFont(FontManager.getRunescapeSmallFont());
        int labelWidth = graphics.getFontMetrics().charsWidth(quantityLabel, labelStart, labelLength);
        // Place needed withdraw count in bottom-right so it never overlaps OSRS's top-left bank stack count.
        int textX = Math.max(bounds.x + LABEL_INSET, bounds.x + bounds.width - labelWidth - LABEL_INSET);
        int textY = bounds.y + bounds.height - LABEL_BOTTOM_INSET;

        graphics.setColor(Color.BLACK);
        graphics.drawChars(quantityLabel, labelStart, labelLength, textX + 1, textY + 1);
        graphics.setColor(HIGHLIGHT_COLOR);
        graphics.drawRect(bounds.x, bounds.y, bounds.width - 1, bounds.height - 1);
        graphics.drawChars(quantityLabel, labelStart, labelLength, textX, textY);
    }

    private int writeQuantityLabel(int quantity) {
        int index = quantityLabel.length;

        do {
            quantityLabel[--index] = (char) ('0' + quantity % 10);
            quantity /= 10;
        } while (quantity > 0);

        quantityLabel[--index] = 'x';
        return index;
    }
}
