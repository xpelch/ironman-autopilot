package com.ironmanautopilot.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

final class WorldLocationTest {
    private static final WorldLocation ORIGIN = new WorldLocation(3200, 3200, 0);

    @Test
    void distanceTo_differentPlanes_returnsMaximumDistance() {
        WorldLocation upstairs = new WorldLocation(3200, 3200, 1);

        int distance = ORIGIN.distanceTo(upstairs);

        assertEquals(Integer.MAX_VALUE, distance);
    }

    @Test
    void distanceTo_samePlaneDifferenceOverflowsInt_capsDistance() {
        WorldLocation west = new WorldLocation(Integer.MIN_VALUE, 0, 0);
        WorldLocation east = new WorldLocation(Integer.MAX_VALUE, 0, 0);

        int distance = west.distanceTo(east);

        assertEquals(Integer.MAX_VALUE, distance);
    }

    @ParameterizedTest(name = "{0} is within radius {2}: {3}")
    @MethodSource("radiusCases")
    void isWithinRadius_targetLocation_matchesPlaneAndDistance(
        String scenario,
        WorldLocation target,
        int radius,
        boolean expected) {
        boolean withinRadius = ORIGIN.isWithinRadius(target, radius);

        assertEquals(expected, withinRadius);
    }

    private static Stream<Arguments> radiusCases() {
        return Stream.of(
            Arguments.of("same plane at the boundary", new WorldLocation(3202, 3201, 0), 2, true),
            Arguments.of("same plane outside the boundary", new WorldLocation(3203, 3200, 0), 2, false),
            Arguments.of("same coordinates on a different plane", new WorldLocation(3200, 3200, 1),
                Integer.MAX_VALUE, false),
            Arguments.of("same location with a negative radius", ORIGIN, -1, false));
    }
}
