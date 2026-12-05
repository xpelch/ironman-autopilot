package com.ironmanautopilot.overlay.navigation;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import net.runelite.client.util.ImageUtil;

public final class GuidanceMarkerIcons {
    private static final String CLUE_PIN_FRAME_RESOURCE = "/util/clue_arrow.png";
    private static final int STAR_SIZE = 20;
    private static final Color STAR_OUTLINE_COLOR = new Color(18, 12, 4, 245);
    private static final Color STAR_OUTER_GOLD = new Color(242, 152, 18);
    private static final Color STAR_INNER_YELLOW = new Color(255, 234, 64);
    private static final Color STAR_WHITE_CORE = new Color(255, 253, 224);

    private GuidanceMarkerIcons() {
    }

    public static BufferedImage createTargetStarIcon() {
        BufferedImage image = new BufferedImage(STAR_SIZE, STAR_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double center = STAR_SIZE / 2.0;
            // Slightly tilted 4-point OSRS starburst silhouette (outer orange-gold, inner yellow, white core).
            double rotationRadians = Math.toRadians(-14.0);
            Path2D.Double outerStar = createFourPointStar(center, center, 8.8, 2.7, rotationRadians);
            Path2D.Double innerStar = createFourPointStar(center, center, 6.4, 1.9, rotationRadians);
            Path2D.Double coreStar = createFourPointStar(center, center, 3.4, 1.2, rotationRadians);

            graphics.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.setColor(STAR_OUTLINE_COLOR);
            graphics.draw(outerStar);

            graphics.setColor(STAR_OUTER_GOLD);
            graphics.fill(outerStar);

            graphics.setColor(STAR_INNER_YELLOW);
            graphics.fill(innerStar);

            graphics.setColor(STAR_WHITE_CORE);
            graphics.fill(coreStar);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    public static BufferedImage createWorldMapPinIcon() {
        return createWorldMapPinIcon(createTargetStarIcon());
    }

    public static BufferedImage createWorldMapPinIcon(BufferedImage innerIcon) {
        BufferedImage icon = innerIcon == null ? createTargetStarIcon() : innerIcon;
        BufferedImage pinFrame = loadCluePinFrame();
        if (pinFrame == null) {
            return icon;
        }

        BufferedImage composed = new BufferedImage(
            pinFrame.getWidth(), pinFrame.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = composed.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(pinFrame, 0, 0, null);
            int maxWidth = Math.max(12, pinFrame.getWidth() - 6);
            int maxHeight = Math.max(12, pinFrame.getHeight() - 10);
            double scale = Math.min(
                (double) maxWidth / Math.max(1, icon.getWidth()),
                (double) maxHeight / Math.max(1, icon.getHeight()));
            int drawWidth = Math.max(1, (int) Math.round(icon.getWidth() * scale));
            int drawHeight = Math.max(1, (int) Math.round(icon.getHeight() * scale));
            int drawX = (pinFrame.getWidth() - drawWidth) / 2;
            int drawY = Math.max(2, (pinFrame.getHeight() - 6 - drawHeight) / 2);
            graphics.drawImage(icon, drawX, drawY, drawWidth, drawHeight, null);
        } finally {
            graphics.dispose();
        }
        return composed;
    }

    private static BufferedImage loadCluePinFrame() {
        try {
            return ImageUtil.loadImageResource(GuidanceMarkerIcons.class, CLUE_PIN_FRAME_RESOURCE);
        } catch (IllegalArgumentException | IllegalStateException ignored) {
            return null;
        }
    }

    private static Path2D.Double createFourPointStar(
            double centerX,
            double centerY,
            double outerRadius,
            double innerRadius,
            double startAngleRadians) {
        Path2D.Double path = new Path2D.Double();
        int points = 8;
        for (int index = 0; index < points; index++) {
            double angle = startAngleRadians + index * (Math.PI / 4.0);
            double radius = (index % 2 == 0) ? outerRadius : innerRadius;
            double pointX = centerX + Math.cos(angle) * radius;
            double pointY = centerY + Math.sin(angle) * radius;
            if (index == 0) {
                path.moveTo(pointX, pointY);
            } else {
                path.lineTo(pointX, pointY);
            }
        }
        path.closePath();
        return path;
    }

    static Polygon createArrowHeadPolygon(double startX, double startY, double tipX, double tipY) {
        double deltaX = tipX - startX;
        double deltaY = tipY - startY;
        double length = Math.hypot(deltaX, deltaY);
        if (length < 1e-6) {
            return new Polygon();
        }

        double unitX = deltaX / length;
        double unitY = deltaY / length;
        double baseX = tipX - unitX * 6.0;
        double baseY = tipY - unitY * 6.0;
        double perpX = -unitY * 3.5;
        double perpY = unitX * 3.5;

        int[] xPoints = {
            (int) Math.round(tipX),
            (int) Math.round(baseX + perpX),
            (int) Math.round(baseX - perpX)
        };
        int[] yPoints = {
            (int) Math.round(tipY),
            (int) Math.round(baseY + perpY),
            (int) Math.round(baseY - perpY)
        };
        return new Polygon(xPoints, yPoints, xPoints.length);
    }
}
