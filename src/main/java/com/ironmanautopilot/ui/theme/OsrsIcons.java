package com.ironmanautopilot.ui.theme;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.Objects;
import javax.swing.Icon;

public final class OsrsIcons {
    private static final int SIZE = 10;

    private OsrsIcons() {
    }

    public static Icon check(Color color) {
        return new PixelIcon(
            color,
            "..........",
            "........#.",
            ".......#..",
            "......#...",
            ".#...#....",
            "..#.#.....",
            "...#......",
            "..........",
            "..........",
            "..........");
    }

    public static Icon cross(Color color) {
        return new PixelIcon(
            color,
            "..........",
            ".#.....#..",
            "..#...#...",
            "...#.#....",
            "....#.....",
            "...#.#....",
            "..#...#...",
            ".#.....#..",
            "..........",
            "..........");
    }

    public static Icon arrowRight(Color color) {
        return new PixelIcon(
            color,
            "..........",
            "..#.......",
            "..##......",
            "..###.....",
            "..####....",
            "..###.....",
            "..##......",
            "..#.......",
            "..........",
            "..........");
    }

    public static Icon bulletSquare(Color color) {
        return new PixelIcon(
            color,
            "..........",
            "..........",
            "..........",
            "....##....",
            "...####...",
            "...####...",
            "....##....",
            "..........",
            "..........",
            "..........");
    }

    public static Icon chevronDown(Color color) {
        return new PixelIcon(
            color,
            "..........",
            "..........",
            "..........",
            "..#####...",
            "...###....",
            "....#.....",
            "..........",
            "..........",
            "..........",
            "..........");
    }

    public static Icon chevronRight(Color color) {
        return new PixelIcon(
            color,
            "..........",
            "..........",
            "...#......",
            "...##.....",
            "...###....",
            "...##.....",
            "...#......",
            "..........",
            "..........",
            "..........");
    }

    public static Icon warning(Color color) {
        return new PixelIcon(
            color,
            "..........",
            "....#.....",
            "...###....",
            "...#.#....",
            "..##.##...",
            "..##.##...",
            ".#######..",
            ".###.###..",
            "#########.",
            "..........");
    }

    public static Icon rewind(Color color) {
        return new PixelIcon(
            color,
            "..........",
            "...###....",
            "..#...#...",
            ".#.....#..",
            ".###....#.",
            "..#....#..",
            "......#...",
            "...###....",
            "..........",
            "..........");
    }

    private static final class PixelIcon implements Icon {
        private final Color color;
        private final String[] rows;

        private PixelIcon(Color color, String... rows) {
            this.color = Objects.requireNonNull(color, "color");
            this.rows = rows;
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D pixels = (Graphics2D) graphics.create(x, y, SIZE, SIZE);
            try {
                pixels.setColor(OsrsTheme.TEXT_SHADOW);
                paintMask(pixels, 1, 1);

                pixels.setColor(color);
                paintMask(pixels, 0, 0);
            } finally {
                pixels.dispose();
            }
        }

        private void paintMask(Graphics2D pixels, int offsetX, int offsetY) {
            for (int rowIndex = 0; rowIndex < rows.length; rowIndex++) {
                paintRow(pixels, rows[rowIndex], rowIndex + offsetY, offsetX);
            }
        }

        private static void paintRow(Graphics2D pixels, String row, int rowY, int offsetX) {
            if (rowY >= SIZE) {
                return;
            }

            for (int columnIndex = 0; columnIndex < row.length(); columnIndex++) {
                if (row.charAt(columnIndex) == '#' && columnIndex + offsetX < SIZE) {
                    pixels.fillRect(columnIndex + offsetX, rowY, 1, 1);
                }
            }
        }
    }
}
