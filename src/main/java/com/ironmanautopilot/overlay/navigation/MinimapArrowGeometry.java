package com.ironmanautopilot.overlay.navigation;

import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.util.Objects;
import java.util.Optional;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;

public final class MinimapArrowGeometry {
    private static final int CAMERA_YAW_MODULUS = 16384;
    private static final double FULL_CIRCLE_RADIANS = Math.PI * 2.0;
    private static final double RIM_INSET_PIXELS = 5.0;
    private static final double MIN_RIM_RADIUS_PIXELS = 4.0;
    private static final double CIRCLE_CONTAINMENT_MARGIN_PIXELS = 2.0;
    private static final double ARROW_LENGTH_PIXELS = 12.0;
    private static final double ARROW_HALF_WIDTH_PIXELS = 5.5;
    private static final double RIM_SHAFT_LENGTH_PIXELS = 13.0;

    private MinimapArrowGeometry() {
    }

    public static Optional<Double> computeBearingRadians(
            WorldPoint playerLocation,
            WorldPoint targetLocation,
            int cameraYawTarget) {
        if (playerLocation == null || targetLocation == null) {
            return Optional.empty();
        }

        int deltaX = targetLocation.getX() - playerLocation.getX();
        int deltaY = targetLocation.getY() - playerLocation.getY();
        if (deltaX == 0 && deltaY == 0) {
            return Optional.empty();
        }

        // Perspective.localToMinimap uses the 14-bit camera yaw target, with North up at zero.
        double yawRadians = Math.floorMod(cameraYawTarget, CAMERA_YAW_MODULUS)
            * FULL_CIRCLE_RADIANS
            / CAMERA_YAW_MODULUS;
        double cosYaw = Math.cos(yawRadians);
        double sinYaw = Math.sin(yawRadians);
        double screenDeltaX = cosYaw * deltaX + sinYaw * deltaY;
        double screenDeltaY = sinYaw * deltaX - cosYaw * deltaY;
        // Normalize IEEE 754 -0.0 to +0.0 so Math.atan2 returns +pi rather than -pi for due West.
        if (screenDeltaY == 0.0) {
            screenDeltaY = 0.0;
        }
        return Optional.of(Math.atan2(screenDeltaY, screenDeltaX));
    }

    public static Polygon createRimArrow(Rectangle minimapBounds, double screenAngleRadians) {
        Objects.requireNonNull(minimapBounds, "minimapBounds");
        double centerX = minimapBounds.getCenterX();
        double centerY = minimapBounds.getCenterY();
        double halfExtent = Math.min(minimapBounds.width, minimapBounds.height) / 2.0;
        double rimRadius = Math.max(MIN_RIM_RADIUS_PIXELS, halfExtent - RIM_INSET_PIXELS);

        double unitX = Math.cos(screenAngleRadians);
        double unitY = Math.sin(screenAngleRadians);
        double tipX = centerX + unitX * rimRadius;
        double tipY = centerY + unitY * rimRadius;

        double baseX = tipX - unitX * ARROW_LENGTH_PIXELS;
        double baseY = tipY - unitY * ARROW_LENGTH_PIXELS;
        double perpX = -unitY * ARROW_HALF_WIDTH_PIXELS;
        double perpY = unitX * ARROW_HALF_WIDTH_PIXELS;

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

    public static Line2D.Double createRimArrowShaft(Rectangle minimapBounds, double screenAngleRadians) {
        Objects.requireNonNull(minimapBounds, "minimapBounds");
        double centerX = minimapBounds.getCenterX();
        double centerY = minimapBounds.getCenterY();
        double halfExtent = Math.min(minimapBounds.width, minimapBounds.height) / 2.0;
        double rimRadius = Math.max(MIN_RIM_RADIUS_PIXELS, halfExtent - RIM_INSET_PIXELS);

        double unitX = Math.cos(screenAngleRadians);
        double unitY = Math.sin(screenAngleRadians);
        double tipX = centerX + unitX * rimRadius;
        double tipY = centerY + unitY * rimRadius;
        double tailX = tipX - unitX * RIM_SHAFT_LENGTH_PIXELS;
        double tailY = tipY - unitY * RIM_SHAFT_LENGTH_PIXELS;
        return new Line2D.Double(tailX, tailY, tipX, tipY);
    }

    public static boolean isWithinMinimapCircle(Rectangle minimapBounds, Point point) {
        if (minimapBounds == null || point == null
                || minimapBounds.width <= 0 || minimapBounds.height <= 0) {
            return false;
        }

        double radius = Math.min(minimapBounds.width, minimapBounds.height) / 2.0
            - CIRCLE_CONTAINMENT_MARGIN_PIXELS;
        if (radius <= 0.0) {
            return false;
        }

        double offsetX = point.getX() - minimapBounds.getCenterX();
        double offsetY = point.getY() - minimapBounds.getCenterY();
        return offsetX * offsetX + offsetY * offsetY <= radius * radius;
    }
}
