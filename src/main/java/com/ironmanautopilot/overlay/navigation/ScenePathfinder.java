package com.ironmanautopilot.overlay.navigation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.CollisionData;
import net.runelite.api.CollisionDataFlag;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;

public final class ScenePathfinder {
    private static final int UNSET_PARENT = -1;
    private static final int ROOT_PARENT = -2;
    private static final int UNSET_PLANE = -1;
    private static final int ADJACENT_CHEBYSHEV_DISTANCE = 1;

    // Cardinal steps precede diagonals so equal-length paths prefer straighter routes.
    private static final int[][] STEP_OFFSETS = {
        {-1, 0},
        {1, 0},
        {0, -1},
        {0, 1},
        {-1, -1},
        {1, -1},
        {-1, 1},
        {1, 1}
    };

    private int cachedBaseX;
    private int cachedBaseY;
    private int cachedPlane = UNSET_PLANE;
    private WorldPoint cachedGoal;
    private WorldPoint cachedStart;
    private List<WorldPoint> cachedPath = List.of();
    private int[] queueBuffer = new int[0];
    private int[] parentBuffer = new int[0];
    private boolean[] visitedBuffer = new boolean[0];

    public ScenePathfinder() {
    }

    public List<WorldPoint> resolvePath(WorldView worldView, WorldPoint start, WorldPoint goal) {
        if (worldView == null || start == null || goal == null) {
            return List.of();
        }

        int plane = worldView.getPlane();
        if (start.getPlane() != plane || goal.getPlane() != plane) {
            return List.of();
        }

        CollisionData[] collisionMaps = worldView.getCollisionMaps();
        if (collisionMaps == null || plane < 0 || plane >= collisionMaps.length || collisionMaps[plane] == null) {
            return List.of();
        }

        int[][] collisionFlags = collisionMaps[plane].getFlags();
        if (collisionFlags == null) {
            return List.of();
        }

        int baseX = worldView.getBaseX();
        int baseY = worldView.getBaseY();
        if (matchesCacheContext(baseX, baseY, plane, goal)) {
            if (start.equals(cachedStart)) {
                return cachedPath;
            }

            int matchIndex = cachedPath.indexOf(start);
            if (matchIndex >= 0) {
                cachedPath = List.copyOf(cachedPath.subList(matchIndex, cachedPath.size()));
                cachedStart = start;
                return cachedPath;
            }
        }

        List<WorldPoint> computedPath = findPath(start, goal, baseX, baseY, collisionFlags);
        cachedBaseX = baseX;
        cachedBaseY = baseY;
        cachedPlane = plane;
        cachedGoal = goal;
        cachedStart = start;
        cachedPath = computedPath;
        return computedPath;
    }

    public List<WorldPoint> findPath(
            WorldPoint start,
            WorldPoint goal,
            int baseX,
            int baseY,
            int[][] collisionFlags) {
        if (start == null || goal == null || collisionFlags == null || collisionFlags.length == 0) {
            return List.of();
        }

        if (start.getPlane() != goal.getPlane()) {
            return List.of();
        }

        int width = collisionFlags.length;
        int height = maxColumnHeight(collisionFlags);
        if (height <= 0) {
            return List.of();
        }

        int startX = start.getX() - baseX;
        int startY = start.getY() - baseY;
        int goalX = goal.getX() - baseX;
        int goalY = goal.getY() - baseY;
        if (!isInBounds(collisionFlags, startX, startY, width)
                || !isInBounds(collisionFlags, goalX, goalY, width)) {
            return List.of();
        }

        boolean goalBlocked = isTileBlocked(collisionFlags, goalX, goalY);
        if (isTargetReached(collisionFlags, startX, startY, goalX, goalY, goalBlocked)) {
            return List.of(start);
        }

        int totalNodes = width * height;
        ensureScratchCapacity(totalNodes);
        int[] queue = queueBuffer;
        int[] parent = parentBuffer;
        boolean[] visited = visitedBuffer;
        Arrays.fill(parent, 0, totalNodes, UNSET_PARENT);
        Arrays.fill(visited, 0, totalNodes, false);

        int startNode = encodeNode(startX, startY, height);
        visited[startNode] = true;
        parent[startNode] = ROOT_PARENT;

        int queueHead = 0;
        int queueTail = 0;
        queue[queueTail++] = startNode;

        int foundNode = UNSET_PARENT;
        while (queueHead < queueTail && foundNode == UNSET_PARENT) {
            int currentNode = queue[queueHead++];
            int currentX = currentNode / height;
            int currentY = currentNode % height;

            for (int[] offset : STEP_OFFSETS) {
                int deltaX = offset[0];
                int deltaY = offset[1];
                int nextX = currentX + deltaX;
                int nextY = currentY + deltaY;
                if (!isInBounds(collisionFlags, nextX, nextY, width)) {
                    continue;
                }

                int nextNode = encodeNode(nextX, nextY, height);
                if (visited[nextNode]) {
                    continue;
                }

                if (!canStep(collisionFlags, currentX, currentY, deltaX, deltaY, width)) {
                    continue;
                }

                visited[nextNode] = true;
                parent[nextNode] = currentNode;
                if (isTargetReached(collisionFlags, nextX, nextY, goalX, goalY, goalBlocked)) {
                    foundNode = nextNode;
                    break;
                }

                queue[queueTail++] = nextNode;
            }
        }

        if (foundNode == UNSET_PARENT) {
            return List.of();
        }

        return reconstructPath(foundNode, parent, baseX, baseY, height, start.getPlane());
    }

    public void clear() {
        cachedBaseX = 0;
        cachedBaseY = 0;
        cachedPlane = UNSET_PLANE;
        cachedGoal = null;
        cachedStart = null;
        cachedPath = List.of();
    }

    private void ensureScratchCapacity(int totalNodes) {
        if (queueBuffer.length < totalNodes) {
            queueBuffer = new int[totalNodes];
            parentBuffer = new int[totalNodes];
            visitedBuffer = new boolean[totalNodes];
        }
    }

    private boolean matchesCacheContext(int baseX, int baseY, int plane, WorldPoint goal) {
        return cachedGoal != null
            && cachedBaseX == baseX
            && cachedBaseY == baseY
            && cachedPlane == plane
            && cachedGoal.equals(goal);
    }

    private static List<WorldPoint> reconstructPath(
            int foundNode,
            int[] parent,
            int baseX,
            int baseY,
            int height,
            int plane) {
        List<WorldPoint> reversedPath = new ArrayList<>();
        int cursor = foundNode;
        while (cursor >= 0) {
            int sceneX = cursor / height;
            int sceneY = cursor % height;
            reversedPath.add(new WorldPoint(baseX + sceneX, baseY + sceneY, plane));
            cursor = parent[cursor];
        }

        Collections.reverse(reversedPath);
        return List.copyOf(reversedPath);
    }

    private static boolean isTargetReached(
            int[][] flags,
            int sceneX,
            int sceneY,
            int goalX,
            int goalY,
            boolean goalBlocked) {
        if (!goalBlocked) {
            return sceneX == goalX && sceneY == goalY;
        }

        int deltaX = goalX - sceneX;
        int deltaY = goalY - sceneY;
        if (deltaX == 0 && deltaY == 0) {
            return true;
        }
        if (Math.max(Math.abs(deltaX), Math.abs(deltaY)) > ADJACENT_CHEBYSHEV_DISTANCE) {
            return false;
        }

        return !isBlockedTowardsGoal(flags[sceneX][sceneY], deltaX, deltaY);
    }

    private static boolean isBlockedTowardsGoal(int standingFlag, int deltaX, int deltaY) {
        if (deltaX > 0 && (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_EAST) != 0) {
            return true;
        }
        if (deltaX < 0 && (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_WEST) != 0) {
            return true;
        }
        if (deltaY > 0 && (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH) != 0) {
            return true;
        }
        if (deltaY < 0 && (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH) != 0) {
            return true;
        }
        if (deltaX != 0 && deltaY != 0) {
            return isDiagonalExitBlocked(standingFlag, deltaX, deltaY);
        }
        return false;
    }

    private static boolean isDiagonalExitBlocked(int standingFlag, int deltaX, int deltaY) {
        if (deltaX > 0 && deltaY > 0) {
            return (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST) != 0;
        }
        if (deltaX < 0 && deltaY > 0) {
            return (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH_WEST) != 0;
        }
        if (deltaX > 0 && deltaY < 0) {
            return (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_EAST) != 0;
        }
        return (standingFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_WEST) != 0;
    }

    private static boolean canStep(
            int[][] flags,
            int fromX,
            int fromY,
            int deltaX,
            int deltaY,
            int width) {
        int nextX = fromX + deltaX;
        int nextY = fromY + deltaY;
        if (!isInBounds(flags, nextX, nextY, width) || isTileBlocked(flags, nextX, nextY)) {
            return false;
        }

        if (deltaX == 0 || deltaY == 0) {
            return canStepCardinal(flags, fromX, fromY, deltaX, deltaY);
        }

        return canStepDiagonal(flags, fromX, fromY, deltaX, deltaY, width);
    }

    private static boolean canStepCardinal(int[][] flags, int fromX, int fromY, int deltaX, int deltaY) {
        int sourceFlag = flags[fromX][fromY];
        int targetFlag = flags[fromX + deltaX][fromY + deltaY];

        if (deltaY > 0) {
            return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH) == 0
                && (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH) == 0;
        }
        if (deltaY < 0) {
            return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH) == 0
                && (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH) == 0;
        }
        if (deltaX > 0) {
            return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_EAST) == 0
                && (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_WEST) == 0;
        }
        return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_WEST) == 0
            && (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_EAST) == 0;
    }

    private static boolean canStepDiagonal(
            int[][] flags,
            int fromX,
            int fromY,
            int deltaX,
            int deltaY,
            int width) {
        int horizontalX = fromX + deltaX;
        int verticalY = fromY + deltaY;
        if (!isInBounds(flags, horizontalX, fromY, width)
                || !isInBounds(flags, fromX, verticalY, width)) {
            return false;
        }

        if (isTileBlocked(flags, horizontalX, fromY) || isTileBlocked(flags, fromX, verticalY)) {
            return false;
        }

        int sourceFlag = flags[fromX][fromY];
        int targetFlag = flags[horizontalX][verticalY];
        if (isDiagonalEdgeBlocked(sourceFlag, targetFlag, deltaX, deltaY)) {
            return false;
        }

        // Both adjacent cardinal two-step routes must stay clear so paths never clip corners.
        boolean horizontalThenVertical = canStepCardinal(flags, fromX, fromY, deltaX, 0)
            && canStepCardinal(flags, horizontalX, fromY, 0, deltaY);
        boolean verticalThenHorizontal = canStepCardinal(flags, fromX, fromY, 0, deltaY)
            && canStepCardinal(flags, fromX, verticalY, deltaX, 0);
        return horizontalThenVertical && verticalThenHorizontal;
    }

    private static boolean isDiagonalEdgeBlocked(int sourceFlag, int targetFlag, int deltaX, int deltaY) {
        if (deltaX > 0 && deltaY > 0) {
            return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST) != 0
                || (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_WEST) != 0;
        }
        if (deltaX < 0 && deltaY > 0) {
            return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH_WEST) != 0
                || (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_EAST) != 0;
        }
        if (deltaX > 0 && deltaY < 0) {
            return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_EAST) != 0
                || (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH_WEST) != 0;
        }
        return (sourceFlag & CollisionDataFlag.BLOCK_MOVEMENT_SOUTH_WEST) != 0
            || (targetFlag & CollisionDataFlag.BLOCK_MOVEMENT_NORTH_EAST) != 0;
    }

    private static boolean isTileBlocked(int[][] flags, int sceneX, int sceneY) {
        return (flags[sceneX][sceneY] & CollisionDataFlag.BLOCK_MOVEMENT_FULL) != 0;
    }

    private static boolean isInBounds(int[][] flags, int sceneX, int sceneY, int width) {
        return sceneX >= 0
            && sceneX < width
            && flags[sceneX] != null
            && sceneY >= 0
            && sceneY < flags[sceneX].length;
    }

    private static int maxColumnHeight(int[][] flags) {
        int maxHeight = 0;
        for (int[] column : flags) {
            if (column != null && column.length > maxHeight) {
                maxHeight = column.length;
            }
        }
        return maxHeight;
    }

    private static int encodeNode(int sceneX, int sceneY, int height) {
        return sceneX * height + sceneY;
    }
}
