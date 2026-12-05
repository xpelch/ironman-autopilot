package com.ironmanautopilot.overlay.bank;

import com.google.inject.Inject;
import com.ironmanautopilot.ui.theme.OsrsTheme;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import java.util.Objects;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

public final class BankTabSummaryOverlay extends Overlay {
    private static final int MAX_MISSING_ITEMS_SHOWN = 3;
    private static final int HORIZONTAL_PADDING = 8;
    private static final int VERTICAL_PADDING = 4;
    private static final int LINE_SPACING = 2;
    private static final int CORNER_ARC = 6;
    private static final int BANK_TITLE_GAP = 4;
    private static final int TOP_EDGE_MARGIN = 4;
    private static final int BACKGROUND_ALPHA = 230;
    private static final Color PILL_BACKGROUND = new Color(
            OsrsTheme.STONE_INSET.getRed(),
            OsrsTheme.STONE_INSET.getGreen(),
            OsrsTheme.STONE_INSET.getBlue(),
            BACKGROUND_ALPHA);

    private final Client client;
    private final AutopilotBankTabController controller;

    @Inject
    public BankTabSummaryOverlay(Client client, AutopilotBankTabController controller) {
        this.client = Objects.requireNonNull(client, "client");
        this.controller = Objects.requireNonNull(controller, "controller");
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(PRIORITY_MED);
    }

    @Override
    public Dimension render(Graphics2D graphics) {
        if (!controller.isTabActive()) {
            return null;
        }

        BankTabItemPlan plan = controller.getCurrentPlan().orElse(null);
        if (plan == null) {
            return null;
        }

        Widget bankUniverse = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        if (bankUniverse == null || bankUniverse.isHidden()) {
            return null;
        }

        Rectangle bankBounds = bankUniverse.getBounds();
        if (bankBounds == null || bankBounds.width <= 0 || bankBounds.height <= 0) {
            return null;
        }

        String summaryLine = formatSummaryLine(plan);
        String missingLine = formatMissingItemsLine(plan.getMissingItems());

        graphics.setFont(FontManager.getRunescapeSmallFont());
        FontMetrics fontMetrics = graphics.getFontMetrics();
        int lineHeight = fontMetrics.getHeight();
        int contentWidth = fontMetrics.stringWidth(summaryLine);
        int contentHeight = lineHeight;

        if (missingLine != null) {
            contentWidth = Math.max(contentWidth, fontMetrics.stringWidth(missingLine));
            contentHeight += LINE_SPACING + lineHeight;
        }

        int pillWidth = contentWidth + HORIZONTAL_PADDING * 2;
        int pillHeight = contentHeight + VERTICAL_PADDING * 2;
        int pillLeft = bankBounds.x + (bankBounds.width - pillWidth) / 2;
        int pillTop = Math.max(TOP_EDGE_MARGIN, bankBounds.y - pillHeight - BANK_TITLE_GAP);

        RoundRectangle2D pillShape = new RoundRectangle2D.Float(
                pillLeft,
                pillTop,
                pillWidth,
                pillHeight,
                CORNER_ARC,
                CORNER_ARC);

        graphics.setColor(PILL_BACKGROUND);
        graphics.fill(pillShape);
        graphics.setColor(OsrsTheme.OSRS_ORANGE);
        graphics.draw(pillShape);

        int textLeft = pillLeft + HORIZONTAL_PADDING;
        int firstLineBaseline = pillTop + VERTICAL_PADDING + fontMetrics.getAscent();
        drawShadowedText(graphics, summaryLine, textLeft, firstLineBaseline, OsrsTheme.OSRS_TEXT);

        if (missingLine != null) {
            int secondLineBaseline = firstLineBaseline + lineHeight + LINE_SPACING;
            drawShadowedText(graphics, missingLine, textLeft, secondLineBaseline, OsrsTheme.OSRS_RED);
        }

        return new Dimension(pillWidth, pillHeight);
    }

    static String formatSummaryLine(BankTabItemPlan plan) {
        return "In Bank: " + plan.getInBankItems().size()
                + " \u00b7 Carried: " + plan.getCarriedItems().size()
                + " \u00b7 Missing: " + plan.getMissingItems().size();
    }

    static String formatMissingItemsLine(List<BankTabItemEntry> missingItems) {
        if (missingItems.isEmpty()) {
            return null;
        }

        int shownCount = Math.min(MAX_MISSING_ITEMS_SHOWN, missingItems.size());
        StringBuilder builder = new StringBuilder("Missing: ");
        for (int index = 0; index < shownCount; index++) {
            if (index > 0) {
                builder.append(", ");
            }

            BankTabItemEntry entry = missingItems.get(index);
            builder.append(entry.getDisplayLabel())
                    .append(" (")
                    .append(entry.getOwnedQuantity())
                    .append('/')
                    .append(entry.getRequiredQuantity())
                    .append(')');
        }

        int remainingCount = missingItems.size() - shownCount;
        if (remainingCount > 0) {
            builder.append(" +").append(remainingCount).append(" more");
        }

        return builder.toString();
    }

    private static void drawShadowedText(
            Graphics2D graphics,
            String text,
            int textLeft,
            int baseline,
            Color foreground) {
        graphics.setColor(OsrsTheme.TEXT_SHADOW);
        graphics.drawString(text, textLeft + 1, baseline + 1);
        graphics.setColor(foreground);
        graphics.drawString(text, textLeft, baseline);
    }
}
