package com.ironmanautopilot.overlay.navigation;

import java.awt.Rectangle;
import java.util.Optional;
import lombok.Value;
import net.runelite.api.Point;
import net.runelite.api.coords.WorldPoint;

public final class WorldMapLineProjection {
    private WorldMapLineProjection() {
    }

    public static Optional<Point> project(WorldPoint worldPoint, MapViewport viewport) {
        if (worldPoint == null || viewport == null || !viewport.isValid()) {
            return Optional.empty();
        }

        float pixelsPerTile = viewport.getWorldMapZoom();
        Rectangle bounds = viewport.getMapBounds();
        Point mapCenter = viewport.getWorldMapPosition();

        int widthInTiles = (int) Math.ceil(bounds.getWidth() / pixelsPerTile);
        int heightInTiles = (int) Math.ceil(bounds.getHeight() / pixelsPerTile);

        // Matches RuneLite WorldMapOverlay.mapWorldPointToGraphicsPoint tile-center projection.
        int minTileY = mapCenter.getY() - heightInTiles / 2;
        int tileOffsetY = worldPoint.getY() - minTileY + 1;
        int tileOffsetX = worldPoint.getX() + widthInTiles / 2 - mapCenter.getX();

        int pixelOffsetX = (int) (tileOffsetX * pixelsPerTile);
        int pixelOffsetY = (int) (tileOffsetY * pixelsPerTile);

        double centerAdjustment = pixelsPerTile - Math.ceil(pixelsPerTile / 2.0f);
        pixelOffsetX += (int) centerAdjustment;
        pixelOffsetY -= (int) centerAdjustment;

        int screenX = bounds.x + pixelOffsetX;
        int screenY = bounds.y + (bounds.height - pixelOffsetY);
        return Optional.of(new Point(screenX, screenY));
    }

    @Value
    public static class MapViewport {
        Point worldMapPosition;
        float worldMapZoom;
        Rectangle mapBounds;

        public MapViewport(Point worldMapPosition, float worldMapZoom, Rectangle mapBounds) {
            this.worldMapPosition = worldMapPosition;
            this.worldMapZoom = worldMapZoom;
            this.mapBounds = mapBounds == null ? null : new Rectangle(mapBounds);
        }

        public Rectangle getMapBounds() {
            return mapBounds == null ? null : new Rectangle(mapBounds);
        }

        public boolean isValid() {
            return worldMapPosition != null
                && mapBounds != null
                && worldMapZoom > 0.0f
                && mapBounds.width > 0
                && mapBounds.height > 0;
        }
    }
}
