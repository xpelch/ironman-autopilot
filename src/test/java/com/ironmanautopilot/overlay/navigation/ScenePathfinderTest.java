package com.ironmanautopilot.overlay.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;
import net.runelite.api.CollisionData;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import org.junit.jupiter.api.Test;

final class ScenePathfinderTest {
    private static final int BASE_X = 3200;
    private static final int BASE_Y = 3200;
    private static final int GRID_SIZE = 16;
    private static final int GROUND_PLANE = 0;

    private final ScenePathfinder pathfinder = new ScenePathfinder();

    @Test
    void findPath_openGrid_returnsShortestPathIncludingDiagonals() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldPoint start = world(1, 1);
        WorldPoint goal = world(5, 4);

        List<WorldPoint> path = pathfinder.findPath(start, goal, BASE_X, BASE_Y, flags);

        assertEquals(5, path.size());
        assertEquals(start, path.get(0));
        assertEquals(goal, path.get(path.size() - 1));
        assertContinuousChebyshevSteps(path);
    }

    @Test
    void findPath_sameTile_returnsSingleStartTile() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldPoint start = world(3, 3);

        List<WorldPoint> path = pathfinder.findPath(start, start, BASE_X, BASE_Y, flags);

        assertEquals(List.of(start), path);
    }

    @Test
    void findPath_differentPlaneOrOutOfBounds_returnsEmpty() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldPoint start = world(2, 2);

        assertTrue(pathfinder.findPath(start, new WorldPoint(BASE_X + 3, BASE_Y + 3, 1), BASE_X, BASE_Y, flags).isEmpty());
        assertTrue(pathfinder.findPath(world(-1, 2), world(2, 2), BASE_X, BASE_Y, flags).isEmpty());
        assertTrue(pathfinder.findPath(start, world(GRID_SIZE, 2), BASE_X, BASE_Y, flags).isEmpty());
        assertTrue(pathfinder.findPath(null, start, BASE_X, BASE_Y, flags).isEmpty());
    }

    @Test
    void findPath_fullBlockWallWithGap_routesAroundWall() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        for (int row = 0; row < 6; row++) {
            flags[3][row] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
        }

        List<WorldPoint> path = pathfinder.findPath(world(1, 2), world(5, 2), BASE_X, BASE_Y, flags);

        assertFalse(path.isEmpty());
        assertEquals(world(1, 2), path.get(0));
        assertEquals(world(5, 2), path.get(path.size() - 1));
        assertTrue(path.stream().noneMatch(tile -> tile.getX() == BASE_X + 3 && tile.getY() < BASE_Y + 6));
        assertContinuousChebyshevSteps(path);
    }

    @Test
    void findPath_directionalWallFlags_respectsCardinalEdges() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        for (int row = 0; row < 5; row++) {
            flags[2][row] |= CollisionDataFlag.BLOCK_MOVEMENT_EAST;
            flags[3][row] |= CollisionDataFlag.BLOCK_MOVEMENT_WEST;
        }

        List<WorldPoint> path = pathfinder.findPath(world(1, 2), world(4, 2), BASE_X, BASE_Y, flags);

        assertFalse(path.isEmpty());
        assertEquals(world(1, 2), path.get(0));
        assertEquals(world(4, 2), path.get(path.size() - 1));
        for (int index = 1; index < path.size(); index++) {
            WorldPoint previous = path.get(index - 1);
            WorldPoint current = path.get(index);
            boolean crossesBlockedEdge =
                previous.getX() == BASE_X + 2 && current.getX() == BASE_X + 3
                    && previous.getY() < BASE_Y + 5 && current.getY() < BASE_Y + 5;
            assertFalse(crossesBlockedEdge, "Path crossed blocked east/west wall edge");
        }
    }

    @Test
    void findPath_cornerObstacle_neverClipsDiagonallyThroughWallCorner() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        flags[2][1] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
        flags[1][2] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;

        List<WorldPoint> path = pathfinder.findPath(world(1, 1), world(2, 2), BASE_X, BASE_Y, flags);

        assertFalse(path.isEmpty());
        assertTrue(path.size() > 2, "Path must detour around pinched corner instead of stepping diagonally");
        assertFalse(path.contains(world(2, 1)));
        assertFalse(path.contains(world(1, 2)));
        assertContinuousChebyshevSteps(path);
    }

    @Test
    void findPath_diagonalBlockFlag_preventsDirectDiagonalStep() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        flags[1][1] = CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST;

        List<WorldPoint> path = pathfinder.findPath(world(1, 1), world(2, 2), BASE_X, BASE_Y, flags);

        assertEquals(3, path.size());
        assertEquals(world(1, 1), path.get(0));
        assertEquals(world(2, 2), path.get(2));
        assertContinuousChebyshevSteps(path);
    }

    @Test
    void findPath_blockedTargetTile_stopsAtNearestAdjacentPassableTile() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldPoint start = world(1, 3);
        WorldPoint blockedStall = world(5, 3);
        flags[5][3] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;

        List<WorldPoint> path = pathfinder.findPath(start, blockedStall, BASE_X, BASE_Y, flags);

        assertFalse(path.isEmpty());
        WorldPoint endTile = path.get(path.size() - 1);
        assertEquals(1, Math.max(Math.abs(endTile.getX() - blockedStall.getX()), Math.abs(endTile.getY() - blockedStall.getY())));
        assertEquals(0, flags[endTile.getX() - BASE_X][endTile.getY() - BASE_Y]);
        assertEquals(world(4, 3), endTile);
    }

    @Test
    void findPath_alreadyAdjacentToBlockedTarget_returnsStartOnly() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        flags[5][5] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
        WorldPoint adjacentStart = world(4, 5);

        List<WorldPoint> path = pathfinder.findPath(adjacentStart, world(5, 5), BASE_X, BASE_Y, flags);

        assertEquals(List.of(adjacentStart), path);
    }

    @Test
    void findPath_unreachableWalledOffGoal_returnsEmpty() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        for (int column = 4; column <= 6; column++) {
            for (int row = 4; row <= 6; row++) {
                if (column != 5 || row != 5) {
                    flags[column][row] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
                }
            }
        }

        List<WorldPoint> path = pathfinder.findPath(world(1, 1), world(5, 5), BASE_X, BASE_Y, flags);

        assertTrue(path.isEmpty());
    }

    @Test
    void findPath_wallSeparatingAdjacentTileFromBlockedGoal_routesAroundWallToUnobstructedSide() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        flags[5][3] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
        // North-south wall along the east edge of column 4 from row 0..5, with a doorway at row 6.
        for (int row = 0; row <= 5; row++) {
            flags[4][row] |= CollisionDataFlag.BLOCK_MOVEMENT_EAST;
            flags[5][row] |= CollisionDataFlag.BLOCK_MOVEMENT_WEST;
        }

        List<WorldPoint> path = pathfinder.findPath(world(3, 3), world(5, 3), BASE_X, BASE_Y, flags);

        assertFalse(path.isEmpty());
        WorldPoint endTile = path.get(path.size() - 1);
        assertTrue(endTile.getX() >= BASE_X + 5, "Must not terminate on the far side of the wall at x=4");
        assertEquals(1, Math.max(Math.abs(endTile.getX() - (BASE_X + 5)), Math.abs(endTile.getY() - (BASE_Y + 3))));
        assertContinuousChebyshevSteps(path);
    }

    @Test
    void resolvePath_sameStartAndOnPathAdvance_reusesAndTrimsCacheWithoutRecomputing() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE, flags);
        WorldPoint start = world(1, 2);
        WorldPoint goal = world(6, 2);

        List<WorldPoint> initialPath = pathfinder.resolvePath(worldView, start, goal);
        assertEquals(6, initialPath.size());

        // Block the middle of the live grid after caching: cache hit and prefix trim must not recompute.
        for (int row = 0; row < GRID_SIZE; row++) {
            flags[4][row] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
        }

        List<WorldPoint> sameTilePath = pathfinder.resolvePath(worldView, start, goal);
        assertEquals(initialPath, sameTilePath);

        WorldPoint thirdTile = initialPath.get(2);
        List<WorldPoint> trimmedPath = pathfinder.resolvePath(worldView, thirdTile, goal);
        assertEquals(initialPath.subList(2, initialPath.size()), trimmedPath);
    }

    @Test
    void resolvePath_offPathStepOrClear_recomputesPath() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE, flags);
        WorldPoint start = world(1, 2);
        WorldPoint goal = world(6, 2);

        List<WorldPoint> initialPath = pathfinder.resolvePath(worldView, start, goal);
        assertEquals(6, initialPath.size());

        for (int row = 0; row < 5; row++) {
            flags[3][row] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
        }

        WorldPoint offPathTile = world(1, 4);
        List<WorldPoint> recomputed = pathfinder.resolvePath(worldView, offPathTile, goal);
        assertFalse(recomputed.isEmpty());
        assertTrue(recomputed.stream().noneMatch(tile -> tile.getX() == BASE_X + 3 && tile.getY() < BASE_Y + 5));

        pathfinder.clear();
        List<WorldPoint> afterClear = pathfinder.resolvePath(worldView, start, goal);
        assertFalse(afterClear.isEmpty());
        assertTrue(afterClear.stream().noneMatch(tile -> tile.getX() == BASE_X + 3 && tile.getY() < BASE_Y + 5));
    }

    @Test
    void resolvePath_basePlaneOrGoalChangeWithoutClear_invalidatesCacheAndRecomputes() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldView initialView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE, flags);
        WorldPoint start = world(2, 2);
        WorldPoint goal = world(6, 2);

        List<WorldPoint> initialPath = pathfinder.resolvePath(initialView, start, goal);
        assertEquals(5, initialPath.size());

        for (int row = 0; row < 5; row++) {
            flags[4][row] = CollisionDataFlag.BLOCK_MOVEMENT_FULL;
        }

        // Changing baseX shifts scene coordinates; cache must invalidate and respect the live wall.
        WorldView shiftedXView = fakeWorldView(BASE_X + 1, BASE_Y, GROUND_PLANE, flags);
        List<WorldPoint> afterBaseXShift = pathfinder.resolvePath(shiftedXView, start, goal);
        assertFalse(afterBaseXShift.isEmpty());
        assertTrue(afterBaseXShift.stream().noneMatch(tile -> tile.getX() == BASE_X + 5 && tile.getY() < BASE_Y + 5));

        // Changing baseY also invalidates cache.
        WorldView shiftedYView = fakeWorldView(BASE_X, BASE_Y + 1, GROUND_PLANE, flags);
        List<WorldPoint> afterBaseYShift = pathfinder.resolvePath(shiftedYView, start, goal);
        assertFalse(afterBaseYShift.isEmpty());
        assertTrue(afterBaseYShift.stream().noneMatch(tile -> tile.getX() == BASE_X + 4 && tile.getY() < BASE_Y + 6));

        // Changing plane invalidates cache.
        int[][] upperFlags = new int[GRID_SIZE][GRID_SIZE];
        WorldView upperPlaneView = fakeWorldView(BASE_X, BASE_Y, 1, upperFlags);
        WorldPoint upperStart = new WorldPoint(BASE_X + 2, BASE_Y + 2, 1);
        WorldPoint upperGoal = new WorldPoint(BASE_X + 5, BASE_Y + 2, 1);
        List<WorldPoint> upperPath = pathfinder.resolvePath(upperPlaneView, upperStart, upperGoal);
        assertEquals(4, upperPath.size());
        assertTrue(upperPath.stream().allMatch(tile -> tile.getPlane() == 1));

        // Changing goal on the same world view invalidates cache.
        WorldPoint newGoal = new WorldPoint(BASE_X + 2, BASE_Y + 5, 1);
        List<WorldPoint> goalChangedPath = pathfinder.resolvePath(upperPlaneView, upperStart, newGoal);
        assertEquals(newGoal, goalChangedPath.get(goalChangedPath.size() - 1));
    }

    @Test
    void resolvePath_nullOrPlaneMismatchOrMissingCollisionMaps_returnsEmpty() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        WorldView worldView = fakeWorldView(BASE_X, BASE_Y, GROUND_PLANE, flags);
        WorldPoint start = world(1, 1);
        WorldPoint goal = world(4, 1);
        WorldPoint upperPlanePoint = new WorldPoint(BASE_X + 4, BASE_Y + 1, 1);

        assertTrue(pathfinder.resolvePath(null, start, goal).isEmpty());
        assertTrue(pathfinder.resolvePath(worldView, null, goal).isEmpty());
        assertTrue(pathfinder.resolvePath(worldView, start, null).isEmpty());
        assertTrue(pathfinder.resolvePath(worldView, upperPlanePoint, goal).isEmpty());
        assertTrue(pathfinder.resolvePath(worldView, start, upperPlanePoint).isEmpty());

        WorldView missingCollisionView = fakeWorldViewWithCollisionMaps(BASE_X, BASE_Y, GROUND_PLANE, null);
        assertTrue(pathfinder.resolvePath(missingCollisionView, start, goal).isEmpty());
    }

    private static WorldPoint world(int sceneX, int sceneY) {
        return new WorldPoint(BASE_X + sceneX, BASE_Y + sceneY, GROUND_PLANE);
    }

    private static void assertContinuousChebyshevSteps(List<WorldPoint> path) {
        for (int index = 1; index < path.size(); index++) {
            WorldPoint previous = path.get(index - 1);
            WorldPoint current = path.get(index);
            int stepDistance = Math.max(
                Math.abs(current.getX() - previous.getX()),
                Math.abs(current.getY() - previous.getY()));
            assertEquals(1, stepDistance, "Consecutive path tiles must be adjacent");
        }
    }

    private static WorldView fakeWorldView(int baseX, int baseY, int plane, int[][] flags) {
        CollisionData[] collisionMaps = new CollisionData[4];
        collisionMaps[plane] = () -> flags;
        return fakeWorldViewWithCollisionMaps(baseX, baseY, plane, collisionMaps);
    }

    private static WorldView fakeWorldViewWithCollisionMaps(
            int baseX, int baseY, int plane, CollisionData[] collisionMaps) {
        return (WorldView) Proxy.newProxyInstance(
            WorldView.class.getClassLoader(),
            new Class<?>[] {WorldView.class},
            (proxy, method, args) -> {
                switch (method.getName()) {
                    case "getId":
                        return WorldView.TOPLEVEL;
                    case "isTopLevel":
                        return true;
                    case "getBaseX":
                        return baseX;
                    case "getBaseY":
                        return baseY;
                    case "getSizeX":
                    case "getSizeY":
                        return GRID_SIZE;
                    case "getPlane":
                        return plane;
                    case "getCollisionMaps":
                        return collisionMaps;
                    case "equals":
                        return proxy == args[0];
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    default:
                        return defaultValue(method.getReturnType());
                }
            });
    }

    private static Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return Boolean.FALSE;
        }
        if (returnType == int.class) {
            return 0;
        }
        if (returnType == long.class) {
            return 0L;
        }
        if (returnType == float.class) {
            return 0.0f;
        }
        if (returnType == double.class) {
            return 0.0d;
        }
        return (byte) 0;
    }
}
