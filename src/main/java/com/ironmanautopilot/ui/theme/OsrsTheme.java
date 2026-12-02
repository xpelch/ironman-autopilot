package com.ironmanautopilot.ui.theme;

import java.awt.Color;
import java.awt.Font;
import net.runelite.client.ui.FontManager;

public final class OsrsTheme {
    public static final Color STONE_BG = new Color(0x3E3529);
    public static final Color STONE_SURFACE = new Color(0x332B21);
    public static final Color STONE_DISCLOSURE = new Color(0x2C251C);
    public static final Color STONE_INSET = new Color(0x241E17);
    public static final Color STONE_UP_NEXT = new Color(0x272119);
    public static final Color STONE_ACTIVE_ROW = new Color(0x47361E);
    public static final Color STONE_BUTTON = new Color(0x4B4135);
    public static final Color STONE_BUTTON_HOVER = new Color(0x5C5041);
    public static final Color STONE_BUTTON_GOLD = new Color(0x6E4814);
    public static final Color STONE_BUTTON_GOLD_HOVER = new Color(0x875A1B);
    public static final Color STONE_BUTTON_GOLD_BEVEL = new Color(0xA36C21);
    public static final Color STONE_TAB_ACTIVE = new Color(0x463C2F);
    public static final Color STONE_TAB_INACTIVE = new Color(0x2F281F);
    public static final Color DIVIDER_DARK = new Color(0x1A1510);
    public static final Color DIVIDER_LIGHT = new Color(0x4E4334);
    public static final Color BEVEL_LIGHT = new Color(0x5B4F3F);
    public static final Color BEVEL_DARK = STONE_INSET;
    public static final Color OUTLINE = new Color(0x0E0B08);
    public static final Color TEXT_SHADOW = Color.BLACK;

    public static final Color OSRS_ORANGE = new Color(0xFF981F);
    public static final Color OSRS_YELLOW = new Color(0xFFFF00);
    public static final Color OSRS_TEXT = new Color(0xE8DEC8);
    public static final Color OSRS_MUTED = new Color(0xA69984);
    public static final Color OSRS_GREEN = new Color(0x28E028);
    public static final Color OSRS_AMBER = new Color(0xFFCC33);
    public static final Color OSRS_RED = new Color(0xFF4A40);
    public static final Color OSRS_QUEST_BLUE = new Color(0x7CC4FF);
    public static final Color READY_BG = new Color(0x1A471A);
    public static final Color AWAY_BG = new Color(0x523814);
    public static final Color BANK_SYNC_BG = new Color(0x473419);
    public static final Color QUEST_HELPER_BG = new Color(0x1E334D);

    public static final Color ROUTE_FILL = new Color(0x0DC10D);
    public static final Color ROUTE_FILL_HIGHLIGHT = new Color(0x5CFF5C);
    public static final Color ROUTE_FILL_SHADOW = new Color(0x067A06);
    public static final Color SKILL_FILL = new Color(0xD98200);
    public static final Color SKILL_FILL_HIGHLIGHT = new Color(0xFFC247);
    public static final Color SKILL_FILL_SHADOW = new Color(0x8A4F00);

    private OsrsTheme() {
    }

    public static Font boldFont() {
        return FontManager.getRunescapeBoldFont();
    }

    public static Font bodyFont() {
        return FontManager.getRunescapeFont();
    }

    public static Font smallFont() {
        return FontManager.getRunescapeSmallFont();
    }
}
