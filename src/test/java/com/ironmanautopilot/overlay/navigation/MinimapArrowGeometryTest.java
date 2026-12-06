package com.ironmanautopilot.overlay.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Polygon;
import java.awt.Rectangle;
import java.util.Optional;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class MinimapArrowGeometryTest {
    private static final double ANGLE_TOLERANCE = 1e-6;
    private static final WorldPoint ORIGIN = new WorldPoint(3200, 3200, 0);
    private static final Rectangle MINIMAP_BOUNDS = new Rectangle(500, 10, 150, 150);

    @ParameterizedTest
    @CsvSource({
        "3200, 3210, 0,    -1.5707963267948966",
        "3210, 3200, 0,     0.0",
        "3200, 3190, 0,     1.5707963267948966",
        "3190, 3200, 0,     3.141592653589793",
        "3200, 3210, 2048, -0.7853981633974483",
        "3200, 3210, 4096,  0.0",
        "3190, 3200, 4096, -1.5707963267948966",
        "3200, 3210, 6144,  0.7853981633974483",
        "3190, 3200, 6144, -0.7853981633974483",
        "3200, 3190, 8192, -1.5707963267948966",
        "3190, 3200, 8192,  0.0",
        "3200, 3210, 10240, 2.356194490192345",
        "3210, 3200, 12288, -1.5707963267948966",
        "3190, 3200, 12288,  1.5707963267948966",
        "3200, 3210, 14336, -2.356194490192345"
    })
    void computeBearingRadians_cardinalTargetsAndCameraYaws_matchesMinimapScreenAxes(
            int targetX, int targetY, int cameraYawTarget, double expectedAngle) {
        WorldPoint target = new WorldPoint(targetX, targetY, 0);

        Optional<Double> bearing = MinimapArrowGeometry.computeBearingRadians(ORIGIN, target, cameraYawTarget);

        assertTrue(bearing.isPresent());
        assertEquals(expectedAngle, bearing.orElseThrow(), ANGLE_TOLERANCE);
    }

    @Test
    void computeBearingRadians_negativeOrOverflowYaw_normalizesModulo16384() {
        WorldPoint targetNorth = new WorldPoint(3200, 3220, 0);

        double baseBearing = MinimapArrowGeometry.computeBearingRadians(ORIGIN, targetNorth, 4096).orElseThrow();
        double wrappedPositive = MinimapArrowGeometry.computeBearingRadians(ORIGIN, targetNorth, 4096 + 16384).orElseThrow();
        double wrappedNegative = MinimapArrowGeometry.computeBearingRadians(ORIGIN, targetNorth, 4096 - 16384).orElseThrow();

        assertEquals(baseBearing, wrappedPositive, ANGLE_TOLERANCE);
        assertEquals(baseBearing, wrappedNegative, ANGLE_TOLERANCE);
    }

    @Test
    void computeBearingRadians_sameTileOrNullPoint_returnsEmpty() {
        assertTrue(MinimapArrowGeometry.computeBearingRadians(ORIGIN, ORIGIN, 0).isEmpty());
        assertTrue(MinimapArrowGeometry.computeBearingRadians(null, ORIGIN, 0).isEmpty());
        assertTrue(MinimapArrowGeometry.computeBearingRadians(ORIGIN, null, 0).isEmpty());
    }

    @Test
    void createRimArrow_pointingNorth_placesTipAtTopRimAndBaseInsideCircle() {
        Polygon arrow = MinimapArrowGeometry.createRimArrow(MINIMAP_BOUNDS, -Math.PI / 2.0);

        assertEquals(3, arrow.npoints);
        double centerX = MINIMAP_BOUNDS.getCenterX();
        double centerY = MINIMAP_BOUNDS.getCenterY();
        assertEquals(Math.round(centerX), arrow.xpoints[0]);
        assertTrue(arrow.ypoints[0] < centerY);
        assertTrue(arrow.ypoints[0] >= MINIMAP_BOUNDS.y);

        double tipRadius = Math.hypot(arrow.xpoints[0] - centerX, arrow.ypoints[0] - centerY);
        double leftBaseRadius = Math.hypot(arrow.xpoints[1] - centerX, arrow.ypoints[1] - centerY);
        double rightBaseRadius = Math.hypot(arrow.xpoints[2] - centerX, arrow.ypoints[2] - centerY);
        assertTrue(leftBaseRadius < tipRadius);
        assertTrue(rightBaseRadius < tipRadius);
    }

    @Test
    void isWithinMinimapCircle_pointsInsideAndOutsideCircle_distinguishesBoundary() {
        Point center = new Point((int) MINIMAP_BOUNDS.getCenterX(), (int) MINIMAP_BOUNDS.getCenterY());
        Point inside = new Point(center.getX() + 50, center.getY() - 30);
        Point cornerOutsideCircle = new Point(MINIMAP_BOUNDS.x + 2, MINIMAP_BOUNDS.y + 2);
        Point farOutside = new Point(MINIMAP_BOUNDS.x - 20, center.getY());

        assertTrue(MinimapArrowGeometry.isWithinMinimapCircle(MINIMAP_BOUNDS, center));
        assertTrue(MinimapArrowGeometry.isWithinMinimapCircle(MINIMAP_BOUNDS, inside));
        assertFalse(MinimapArrowGeometry.isWithinMinimapCircle(MINIMAP_BOUNDS, cornerOutsideCircle));
        assertFalse(MinimapArrowGeometry.isWithinMinimapCircle(MINIMAP_BOUNDS, farOutside));
        assertFalse(MinimapArrowGeometry.isWithinMinimapCircle(MINIMAP_BOUNDS, null));
    }

    @Test
    void createRimArrow_nullBounds_throwsNullPointerException() {
        assertThrows(NullPointerException.class, () -> MinimapArrowGeometry.createRimArrow(null, 0.0));
    }
}
