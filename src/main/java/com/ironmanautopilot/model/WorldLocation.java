package com.ironmanautopilot.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;

@Getter
@EqualsAndHashCode
public final class WorldLocation {
    private static final int MIN_PLANE = 0;
    private static final int MAX_PLANE = 3;

    private final int x;
    private final int y;
    private final int plane;

    public WorldLocation(int x, int y, int plane) {
        if (plane < MIN_PLANE || plane > MAX_PLANE) {
            throw new IllegalArgumentException("Plane must be between 0 and 3");
        }

        this.x = x;
        this.y = y;
        this.plane = plane;
    }

    public int distanceTo(WorldLocation other) {
        if (plane != other.plane) {
            return Integer.MAX_VALUE;
        }

        long horizontalDistance = Math.abs((long) x - other.x);
        long verticalDistance = Math.abs((long) y - other.y);
        return (int) Math.min(Integer.MAX_VALUE, Math.max(horizontalDistance, verticalDistance));
    }
}
