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

        private static void paintRow(Graphics2D pixels, String row, int y, int offsetX) {
            if (y >= SIZE) {
                return;
            }

            for (int x = 0; x < row.length(); x++) {
                if (row.charAt(x) == '#' && x + offsetX < SIZE) {
                    pixels.fillRect(x + offsetX, y, 1, 1);
                }
            }
        }
    }
}
