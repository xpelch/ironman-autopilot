package com.ironmanautopilot.ui.theme;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

final class OsrsThemePrimitivesTest {
    private static final Color ICON_COLOR = OsrsTheme.OSRS_RED;
    private static final Dimension BUTTON_SIZE = new Dimension(72, 20);
    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
    private static final int PNG_COLOR_TYPE_OFFSET = 25;
    private static final int PNG_RGBA_COLOR_TYPE = 6;

    @ParameterizedTest
    @EnumSource(OsrsBevelBorder.Mode.class)
    void paintBorder_eachMode_drawsOnePixelBevelAndLeavesActiveTabOpen(OsrsBevelBorder.Mode mode) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = new JPanel();
            panel.setOpaque(false);
            panel.setBorder(new OsrsBevelBorder(mode));

            BufferedImage image = paint(panel, new Dimension(20, 12));

            boolean raised = mode == OsrsBevelBorder.Mode.RAISED || mode == OsrsBevelBorder.Mode.TAB_ACTIVE;
            boolean activeTab = mode == OsrsBevelBorder.Mode.TAB_ACTIVE;
            assertEquals(OsrsTheme.OUTLINE.getRGB(), image.getRGB(0, 0));
            assertEquals((raised ? OsrsTheme.BEVEL_LIGHT : OsrsTheme.BEVEL_DARK).getRGB(), image.getRGB(8, 1));
            assertEquals(activeTab ? 0 : OsrsTheme.OUTLINE.getRGB(), image.getRGB(8, 11));
            assertEquals(activeTab ? 0 : 2, panel.getInsets().bottom);
        });
    }

    @Test
    void paintComponent_divider_drawsOnlyTwoEngravedLines() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OsrsDivider divider = new OsrsDivider();

            BufferedImage image = paint(divider, new Dimension(20, 4));

            assertEquals(2, divider.getPreferredSize().height);
            assertEquals(OsrsTheme.DIVIDER_DARK.getRGB(), image.getRGB(9, 0));
            assertEquals(OsrsTheme.DIVIDER_LIGHT.getRGB(), image.getRGB(9, 1));
            assertEquals(0, image.getRGB(9, 2));
        });
    }

    @ParameterizedTest
    @MethodSource("icons")
    void paintIcon_eachSymbol_drawsOpaquePixelsInsideTenPixelBounds(Icon icon) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            BufferedImage image = new BufferedImage(14, 14, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            try {
                icon.paintIcon(null, graphics, 2, 2);
            } finally {
                graphics.dispose();
            }

            assertEquals(10, icon.getIconWidth());
            assertEquals(10, icon.getIconHeight());
            assertEquals(0, image.getRGB(1, 10));
            assertEquals(0, image.getRGB(12, 10));
            assertTrue(Arrays.stream(pixels(image)).anyMatch(pixel -> pixel == ICON_COLOR.getRGB()));
            assertTrue(Arrays.stream(pixels(image)).anyMatch(pixel -> pixel == OsrsTheme.TEXT_SHADOW.getRGB()));
            assertTrue(Arrays.stream(pixels(image))
                .allMatch(pixel -> pixel == 0
                    || pixel == ICON_COLOR.getRGB()
                    || pixel == OsrsTheme.TEXT_SHADOW.getRGB()));
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void paintComponent_shadowLabel_paintsTextShadowAndOptionalIcon(boolean withIcon) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OsrsShadowLabel label = withIcon
                ? new OsrsShadowLabel("Ironman", OsrsIcons.bulletSquare(ICON_COLOR))
                : new OsrsShadowLabel("Ironman");
            label.setOpaque(withIcon);
            label.setBackground(OsrsTheme.STONE_BG);

            BufferedImage image = paint(label, new Dimension(96, 20));

            int[] colors = pixels(image);
            assertTrue(Arrays.stream(colors).anyMatch(pixel -> pixel == Color.BLACK.getRGB()));
            assertEquals(withIcon, Arrays.stream(colors).anyMatch(pixel -> pixel == ICON_COLOR.getRGB()));
        });
    }

    @ParameterizedTest
    @EnumSource(OsrsStoneButton.Variant.class)
    void paintComponent_stoneButton_updatesSurfaceAndBevelAcrossModelStates(OsrsStoneButton.Variant variant)
        throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OsrsStoneButton button = new OsrsStoneButton("Activate", variant);
            boolean gold = variant == OsrsStoneButton.Variant.GOLD;
            Color stone = gold ? OsrsTheme.STONE_BUTTON_GOLD : OsrsTheme.STONE_BUTTON;
            Color hover = gold ? OsrsTheme.STONE_BUTTON_GOLD_HOVER : OsrsTheme.STONE_BUTTON_HOVER;
            Color highlight = gold ? OsrsTheme.STONE_BUTTON_GOLD_BEVEL : OsrsTheme.BEVEL_LIGHT;

            assertEquals(stone.getRGB(), paint(button, BUTTON_SIZE).getRGB(3, 3));
            assertEquals(highlight.getRGB(), paint(button, BUTTON_SIZE).getRGB(8, 1));
            assertEquals(Cursor.HAND_CURSOR, button.getCursor().getType());

            button.getModel().setRollover(true);
            assertEquals(hover.getRGB(), paint(button, BUTTON_SIZE).getRGB(3, 3));

            button.getModel().setArmed(true);
            button.getModel().setPressed(true);
            assertEquals(OsrsTheme.BEVEL_DARK.getRGB(), paint(button, BUTTON_SIZE).getRGB(8, 1));

            button.setEnabled(false);
            assertEquals(OsrsTheme.STONE_DISCLOSURE.getRGB(), paint(button, BUTTON_SIZE).getRGB(3, 3));
        });
    }

    @Test
    void setSelectedChip_selectedChip_paintsSelectedSurfaceAndSunkenBorder() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OsrsStoneButton chip = new OsrsStoneButton("Quick", OsrsStoneButton.Variant.CHIP);
            chip.setSelectedChip(true);

            BufferedImage image = paint(chip, BUTTON_SIZE);

            assertTrue(chip.isSelected());
            assertEquals(OsrsTheme.STONE_ACTIVE_ROW.getRGB(), image.getRGB(3, 3));
            assertEquals(OsrsTheme.BEVEL_DARK.getRGB(), image.getRGB(8, 1));
        });
    }

    @ParameterizedTest
    @EnumSource(OsrsProgressBar.Variant.class)
    void paintComponent_halfProgress_drawsPixelFillAndUnfilledTrough(OsrsProgressBar.Variant variant)
        throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OsrsProgressBar bar = new OsrsProgressBar(variant);
            bar.setPercent(50);

            BufferedImage image = paint(bar, new Dimension(24, 8));

            boolean route = variant == OsrsProgressBar.Variant.ROUTE;
            assertEquals(8, bar.getPreferredSize().height);
            assertEquals((route ? OsrsTheme.ROUTE_FILL_HIGHLIGHT : OsrsTheme.SKILL_FILL_HIGHLIGHT).getRGB(),
                image.getRGB(2, 2));
            assertEquals((route ? OsrsTheme.ROUTE_FILL : OsrsTheme.SKILL_FILL).getRGB(), image.getRGB(11, 3));
            assertEquals((route ? OsrsTheme.ROUTE_FILL_SHADOW : OsrsTheme.SKILL_FILL_SHADOW).getRGB(),
                image.getRGB(11, 5));
            assertEquals(OsrsTheme.STONE_INSET.getRGB(), image.getRGB(12, 3));
        });
    }

    @ParameterizedTest
    @EnumSource(OsrsTagBadge.Variant.class)
    void paintComponent_tagBadge_paintsBlackOutlineHighlightAndVariantSurface(OsrsTagBadge.Variant variant)
        throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            OsrsTagBadge badge = new OsrsTagBadge("Status", variant);

            BufferedImage image = paint(badge, new Dimension(80, 18));

            int surface = badge.getBackground().getRGB();
            assertEquals(Color.BLACK.getRGB(), image.getRGB(0, 0));
            assertEquals(Color.BLACK.getRGB(), image.getRGB(79, 17));
            assertEquals(surface, image.getRGB(72, 6));
            assertTrue(image.getRGB(72, 1) != surface);
            assertEquals(image.getRGB(72, 1), image.getRGB(1, 6));
        });
    }

    @Test
    void read_bundledNavigationIcon_decodesSixteenPixelRgbaPng() throws IOException {
        byte[] bytes;
        try (InputStream input = OsrsThemePrimitivesTest.class.getResourceAsStream("/com/ironmanautopilot/icon.png")) {
            assertNotNull(input);
            bytes = input.readAllBytes();
        }

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));

        assertArrayEquals(PNG_SIGNATURE, Arrays.copyOf(bytes, PNG_SIGNATURE.length));
        assertEquals(PNG_RGBA_COLOR_TYPE, bytes[PNG_COLOR_TYPE_OFFSET]);
        assertNotNull(image);
        assertEquals(16, image.getWidth());
        assertEquals(16, image.getHeight());
        assertTrue(image.getColorModel().hasAlpha());
        assertEquals(0, image.getRGB(0, 0));
        assertTrue(Arrays.stream(pixels(image)).anyMatch(pixel -> (pixel >>> 24) == 255));
    }

    private static BufferedImage paint(JComponent component, Dimension size) {
        component.setSize(size);
        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();

        try {
            component.paint(graphics);
        } finally {
            graphics.dispose();
        }

        return image;
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static Stream<Icon> icons() {
        return Stream.of(
            OsrsIcons.check(ICON_COLOR),
            OsrsIcons.cross(ICON_COLOR),
            OsrsIcons.arrowRight(ICON_COLOR),
            OsrsIcons.bulletSquare(ICON_COLOR),
            OsrsIcons.chevronDown(ICON_COLOR),
            OsrsIcons.chevronRight(ICON_COLOR),
            OsrsIcons.warning(ICON_COLOR),
            OsrsIcons.rewind(ICON_COLOR));
    }
}
