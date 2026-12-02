package com.ironmanautopilot.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public final class WorldLocation {
    private static final int MIN_PLANE = 0;
    private static final int MAX_PLANE = 3;

    private final int worldX;
    private final int worldY;
    private final int plane;

    public WorldLocation(int worldX, int worldY, int plane) {
        if (plane < MIN_PLANE || plane > MAX_PLANE) {
            throw new IllegalArgumentException("Plane must be between 0 and 3");
        }

        this.worldX = worldX;
        this.worldY = worldY;
        this.plane = plane;
    }

    public int distanceTo(WorldLocation other) {
        if (plane != other.plane) {
            return Integer.MAX_VALUE;
        }

        long horizontalDistance = Math.abs((long) worldX - other.worldX);
        long verticalDistance = Math.abs((long) worldY - other.worldY);

        return (int) Math.min(Integer.MAX_VALUE, Math.max(horizontalDistance, verticalDistance));
    }

    public boolean isWithinRadius(WorldLocation target, int radius) {
        return radius >= 0 && plane == target.plane && distanceTo(target) <= radius;
    }
}
