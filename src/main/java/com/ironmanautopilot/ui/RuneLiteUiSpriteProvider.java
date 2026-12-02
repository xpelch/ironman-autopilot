package com.ironmanautopilot.ui;

import com.ironmanautopilot.IronmanAutopilotPlugin;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.Optional;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import net.runelite.api.Skill;
import net.runelite.api.SpriteID;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.client.util.ImageUtil;

public final class RuneLiteUiSpriteProvider implements UiSpriteProvider {
    private static final int ITEM_WIDTH = 16;
    private static final int SPRITE_SIZE = 14;

    private final ItemManager itemManager;
    private final SkillIconManager skillIconManager;
    private final SpriteManager spriteManager;
    private final BufferedImage pluginIcon;

    public RuneLiteUiSpriteProvider(
        ItemManager itemManager,
        SkillIconManager skillIconManager,
        SpriteManager spriteManager) {
        this.itemManager = itemManager;
        this.skillIconManager = skillIconManager;
        this.spriteManager = spriteManager;
        pluginIcon = ImageUtil.loadImageResource(IronmanAutopilotPlugin.class, "icon.png");
    }

    @Override
    public BufferedImage getPluginIcon() {
        return pluginIcon;
    }

    @Override
    public void applyItemIcon(JLabel label, int itemId, int quantity) {
        AsyncBufferedImage image = itemManager.getImage(itemId, quantity, false);
        image.addTo(label);

        // Keep painting the same buffered image as RuneLite fills it and repaints the label.
        label.setIcon(new SpriteIcon(image, ITEM_WIDTH, SPRITE_SIZE));
    }

    @Override
    public Optional<ImageIcon> getSkillIcon(Skill skill) {
        return Optional.ofNullable(skillIconManager.getSkillImage(skill, true))
            .map(image -> new SpriteIcon(image, SPRITE_SIZE, SPRITE_SIZE));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void applyQuestIcon(JLabel label) {
        label.addPropertyChangeListener("icon", new PropertyChangeListener() {
            @Override
            public void propertyChange(PropertyChangeEvent event) {
                if (event.getNewValue() instanceof ImageIcon) {
                    label.removePropertyChangeListener("icon", this);
                    ImageIcon sprite = (ImageIcon) event.getNewValue();
                    label.setIcon(new SpriteIcon(sprite.getImage(), SPRITE_SIZE, SPRITE_SIZE));
                }
            }
        });

        // RuneLite 1.13.9 exposes the quest tab sprite only in the legacy SpriteID.
        spriteManager.addSpriteTo(label, SpriteID.TAB_QUESTS, 0);
    }

    private static final class SpriteIcon extends ImageIcon {
        private final int width;
        private final int height;

        private SpriteIcon(Image image, int width, int height) {
            super(image);
            this.width = width;
            this.height = height;
        }

        @Override
        public int getIconWidth() {
            return width;
        }

        @Override
        public int getIconHeight() {
            return height;
        }

        @Override
        public void paintIcon(Component component, Graphics graphics, int left, int top) {
            Graphics2D paint = (Graphics2D) graphics.create();

            try {
                paint.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                paint.drawImage(getImage(), left, top, width, height, component);
            } finally {
                paint.dispose();
            }
        }
    }
}
