package com.ironmanautopilot.overlay.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Rectangle;
import java.util.Optional;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;
import org.junit.jupiter.api.Test;

final class WorldMapLineProjectionTest {
    private static final Point MAP_CENTER = new Point(3200, 3200);
    private static final Rectangle MAP_BOUNDS = new Rectangle(100, 50, 400, 200);

    @Test
    void project_centerTile_landsAtViewportCenter() {
        WorldMapLineProjection.MapViewport viewport =
            new WorldMapLineProjection.MapViewport(MAP_CENTER, 4.0f, MAP_BOUNDS);

        Optional<Point> projected =
            WorldMapLineProjection.project(new WorldPoint(3200, 3200, 0), viewport);

        assertEquals(Optional.of(new Point(302, 148)), projected);
    }

    @Test
    void project_eastAndNorthOffsets_scaleWithZoomAndFlipYAxis() {
        WorldMapLineProjection.MapViewport zoomFour =
            new WorldMapLineProjection.MapViewport(MAP_CENTER, 4.0f, MAP_BOUNDS);
        WorldMapLineProjection.MapViewport zoomTwo =
            new WorldMapLineProjection.MapViewport(MAP_CENTER, 2.0f, MAP_BOUNDS);

        Point originFour = WorldMapLineProjection.project(new WorldPoint(3200, 3200, 0), zoomFour).orElseThrow();
        Point eastTenFour = WorldMapLineProjection.project(new WorldPoint(3210, 3200, 0), zoomFour).orElseThrow();
        Point northTenFour = WorldMapLineProjection.project(new WorldPoint(3200, 3210, 0), zoomFour).orElseThrow();

        Point originTwo = WorldMapLineProjection.project(new WorldPoint(3200, 3200, 0), zoomTwo).orElseThrow();
        Point eastTenTwo = WorldMapLineProjection.project(new WorldPoint(3210, 3200, 0), zoomTwo).orElseThrow();

        assertEquals(40, eastTenFour.getX() - originFour.getX());
        assertEquals(0, eastTenFour.getY() - originFour.getY());
        assertEquals(0, northTenFour.getX() - originFour.getX());
        assertEquals(-40, northTenFour.getY() - originFour.getY());
        assertEquals(20, eastTenTwo.getX() - originTwo.getX());
    }

    @Test
    void project_nonZeroBoundsOrigin_shiftsByWidgetTopLeft() {
        Rectangle shiftedBounds = new Rectangle(250, 120, 400, 200);
        WorldMapLineProjection.MapViewport baseViewport =
            new WorldMapLineProjection.MapViewport(MAP_CENTER, 4.0f, MAP_BOUNDS);
        WorldMapLineProjection.MapViewport shiftedViewport =
            new WorldMapLineProjection.MapViewport(MAP_CENTER, 4.0f, shiftedBounds);
        WorldPoint tile = new WorldPoint(3205, 3195, 0);

        Point basePoint = WorldMapLineProjection.project(tile, baseViewport).orElseThrow();
        Point shiftedPoint = WorldMapLineProjection.project(tile, shiftedViewport).orElseThrow();

        assertEquals(150, shiftedPoint.getX() - basePoint.getX());
        assertEquals(70, shiftedPoint.getY() - basePoint.getY());
    }

    @Test
    void project_invalidInputs_returnsEmpty() {
        WorldPoint tile = new WorldPoint(3200, 3200, 0);
        WorldMapLineProjection.MapViewport valid =
            new WorldMapLineProjection.MapViewport(MAP_CENTER, 4.0f, MAP_BOUNDS);

        assertTrue(WorldMapLineProjection.project(null, valid).isEmpty());
        assertTrue(WorldMapLineProjection.project(tile, null).isEmpty());
        assertTrue(WorldMapLineProjection.project(
            tile, new WorldMapLineProjection.MapViewport(null, 4.0f, MAP_BOUNDS)).isEmpty());
        assertTrue(WorldMapLineProjection.project(
            tile, new WorldMapLineProjection.MapViewport(MAP_CENTER, 0.0f, MAP_BOUNDS)).isEmpty());
        assertTrue(WorldMapLineProjection.project(
            tile, new WorldMapLineProjection.MapViewport(MAP_CENTER, 4.0f, new Rectangle(0, 0, 0, 100))).isEmpty());
    }
}
