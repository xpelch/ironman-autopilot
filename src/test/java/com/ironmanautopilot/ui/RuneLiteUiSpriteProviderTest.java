package com.ironmanautopilot.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.SpriteID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.AsyncBufferedImage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

final class RuneLiteUiSpriteProviderTest {
    private final ItemManager items = mock(ItemManager.class);
    private final SpriteManager sprites = mock(SpriteManager.class);
    private final RuneLiteUiSpriteProvider provider =
        new RuneLiteUiSpriteProvider(items, new SkillIconManager(), sprites);

    @Test
    void applyItemIcon_imageLoadsLater_repaintsAndDrawsPopulatedBuffer() throws Exception {
        AsyncBufferedImage image = new AsyncBufferedImage(
            mock(ClientThread.class), 36, 32, BufferedImage.TYPE_INT_ARGB);
        when(items.getImage(ItemID.COINS, 500, false)).thenReturn(image);
        AtomicReference<JLabel> result = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            JLabel label = spy(new JLabel());
            provider.applyItemIcon(label, ItemID.COINS, 500);
            clearInvocations(label);
            result.set(label);
        });

        fill(image, Color.YELLOW);
        image.loaded();

        SwingUtilities.invokeAndWait(() -> {
            JLabel label = result.get();
            verify(label).repaint();
            assertIcon(label, 16, 14, Color.YELLOW);
        });
    }

    @Test
    @SuppressWarnings("deprecation")
    void applyQuestIcon_spriteCallback_installsOneScaledIconOnEdt() throws Exception {
        AtomicReference<Consumer<BufferedImage>> callback = new AtomicReference<>();
        doAnswer(call -> {
            callback.set(call.getArgument(2));
            return null;
        }).when(sprites).getSpriteAsync(
            eq(SpriteID.TAB_QUESTS), eq(0), ArgumentMatchers.<Consumer<BufferedImage>>any());
        AtomicReference<JLabel> result = new AtomicReference<>();
        AtomicInteger updates = new AtomicInteger();
        AtomicBoolean updatedOnEdt = new AtomicBoolean();
        SwingUtilities.invokeAndWait(() -> {
            JLabel label = new JLabel();
            label.addPropertyChangeListener("icon", event -> {
                updates.incrementAndGet();
                updatedOnEdt.set(SwingUtilities.isEventDispatchThread());
            });
            provider.applyQuestIcon(label);
            result.set(label);
        });
        BufferedImage sprite = new BufferedImage(30, 22, BufferedImage.TYPE_INT_ARGB);
        fill(sprite, Color.RED);

        callback.get().accept(sprite);

        SwingUtilities.invokeAndWait(() -> {
            assertTrue(updatedOnEdt.get());
            assertEquals(1, updates.get());
            assertIcon(result.get(), 14, 14, Color.RED);
        });
    }

    private static void fill(BufferedImage image, Color color) {
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(color);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        } finally {
            graphics.dispose();
        }
    }

    private static void assertIcon(JLabel label, int width, int height, Color color) {
        Icon icon = label.getIcon();
        assertEquals(width, icon.getIconWidth());
        assertEquals(height, icon.getIconHeight());
        BufferedImage rendered = new BufferedImage(width + 1, height + 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = rendered.createGraphics();
        try {
            icon.paintIcon(label, graphics, 0, 0);
        } finally {
            graphics.dispose();
        }
        assertEquals(color.getRGB(), rendered.getRGB(width - 1, height - 1));
        assertEquals(0, rendered.getRGB(width, height - 1));
        assertEquals(0, rendered.getRGB(width - 1, height));
    }
}
