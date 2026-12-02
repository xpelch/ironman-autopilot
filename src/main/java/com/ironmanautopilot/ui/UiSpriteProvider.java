package com.ironmanautopilot.ui;

import java.awt.image.BufferedImage;
import java.util.Optional;
import javax.swing.ImageIcon;
import javax.swing.JLabel;
import net.runelite.api.Skill;

public interface UiSpriteProvider {
    BufferedImage getPluginIcon();

    void applyItemIcon(JLabel label, int itemId, int quantity);

    Optional<ImageIcon> getSkillIcon(Skill skill);

    void applyQuestIcon(JLabel label);
}
