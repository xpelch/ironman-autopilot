package com.ironmanautopilot.overlay.navigation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.runelite.api.Actor;
import net.runelite.api.AmbientSoundEffect;
import net.runelite.api.CollisionData;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.Deque;
import net.runelite.api.GraphicsObject;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Projectile;
import net.runelite.api.Projection;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WorldEntity;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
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
    void resolvePath_sameStartAndOnPathAdvance_reusesAndTrimsCacheWithoutRecomputing() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        StubWorldView worldView = new StubWorldView(BASE_X, BASE_Y, GROUND_PLANE, flags);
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
    void resolvePath_offPathStepOrClearOrContextChange_recomputesPath() {
        int[][] flags = new int[GRID_SIZE][GRID_SIZE];
        StubWorldView worldView = new StubWorldView(BASE_X, BASE_Y, GROUND_PLANE, flags);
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

    private static final class StubWorldView implements WorldView {
        private final int baseX;
        private final int baseY;
        private final int plane;
        private final CollisionData[] collisionMaps;

        private StubWorldView(int baseX, int baseY, int plane, int[][] flags) {
            this.baseX = baseX;
            this.baseY = baseY;
            this.plane = plane;
            this.collisionMaps = new CollisionData[4];
            this.collisionMaps[plane] = () -> flags;
        }

        @Override
        public int getId() {
            return TOPLEVEL;
        }

        @Override
        public boolean isTopLevel() {
            return true;
        }

        @Override
        public Deque<AmbientSoundEffect> getAmbientSoundEffects() {
            return null;
        }

        @Override
        public Scene getScene() {
            return null;
        }

        @Override
        public IndexedObjectSet<? extends Player> players() {
            return null;
        }

        @Override
        public IndexedObjectSet<? extends NPC> npcs() {
            return null;
        }

        @Override
        public IndexedObjectSet<? extends WorldEntity> worldEntities() {
            return null;
        }

        @Override
        public IndexedObjectSet<? extends WorldView> worldViews() {
            return null;
        }

        @Override
        public CollisionData[] getCollisionMaps() {
            return collisionMaps;
        }

        @Override
        public int getPlane() {
            return plane;
        }

        @Override
        public int[][][] getTileHeights() {
            return null;
        }

        @Override
        public byte[][][] getTileSettings() {
            return null;
        }

        @Override
        public int getSizeX() {
            return GRID_SIZE;
        }

        @Override
        public int getSizeY() {
            return GRID_SIZE;
        }

        @Override
        public int getBaseX() {
            return baseX;
        }

        @Override
        public int getBaseY() {
            return baseY;
        }

        @Override
        public Projectile createProjectile(
                int id,
                int plane,
                int startX,
                int startY,
                int startZ,
                int startCycle,
                int endCycle,
                int slope,
                int startHeight,
                int endHeight,
                Actor target,
                int targetX,
                int targetY) {
            return null;
        }

        @Override
        public Deque<GraphicsObject> getGraphicsObjects() {
            return null;
        }

        @Override
        public Tile getSelectedSceneTile() {
            return null;
        }

        @Override
        public boolean isInstance() {
            return false;
        }

        @Override
        public int[][][] getInstanceTemplateChunks() {
            return null;
        }

        @Override
        public int[] getMapRegions() {
            return new int[0];
        }

        @Override
        public boolean contains(WorldPoint worldPoint) {
            return true;
        }

        @Override
        public boolean contains(LocalPoint localPoint) {
            return true;
        }

        @Override
        public Projection getMainWorldProjection() {
            return null;
        }

        @Override
        public Projection getCanvasProjection() {
            return null;
        }

        @Override
        public int getYellowClickAction() {
            return 0;
        }

        @Override
        public int getTileHeight(int localX, int localY, int plane) {
            return 0;
        }
    }
}
