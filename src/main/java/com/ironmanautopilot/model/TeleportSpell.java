package com.ironmanautopilot.model;

import lombok.Getter;

@Getter
public enum TeleportSpell {
    HOME_TELEPORT(Spellbook.STANDARD, 1, "Home Teleport"),
    VARROCK_TELEPORT(Spellbook.STANDARD, 25, "Varrock Teleport"),
    LUMBRIDGE_TELEPORT(Spellbook.STANDARD, 31, "Lumbridge Teleport"),
    FALADOR_TELEPORT(Spellbook.STANDARD, 37, "Falador Teleport"),
    TELEPORT_TO_HOUSE(Spellbook.STANDARD, 40, "Teleport to House"),
    CAMELOT_TELEPORT(Spellbook.STANDARD, 45, "Camelot Teleport"),
    KOUREND_CASTLE_TELEPORT(Spellbook.STANDARD, 48, "Kourend Castle Teleport"),
    ARDOUGNE_TELEPORT(Spellbook.STANDARD, 51, "Ardougne Teleport"),
    CIVITAS_ILLA_FORTIS_TELEPORT(Spellbook.STANDARD, 54, "Civitas Illa Fortis Teleport"),
    WATCHTOWER_TELEPORT(Spellbook.STANDARD, 58, "Watchtower Teleport"),
    TROLLHEIM_TELEPORT(Spellbook.STANDARD, 61, "Trollheim Teleport"),
    APE_ATOLL_TELEPORT(Spellbook.STANDARD, 64, "Ape Atoll Teleport"),
    PADDEWWA_TELEPORT(Spellbook.ANCIENT, 54, "Paddewwa Teleport"),
    SENNTISTEN_TELEPORT(Spellbook.ANCIENT, 60, "Senntisten Teleport"),
    KHARYRLL_TELEPORT(Spellbook.ANCIENT, 66, "Kharyrll Teleport"),
    LASSAR_TELEPORT(Spellbook.ANCIENT, 72, "Lassar Teleport"),
    DAREEYAK_TELEPORT(Spellbook.ANCIENT, 78, "Dareeyak Teleport"),
    CARRALLANGER_TELEPORT(Spellbook.ANCIENT, 84, "Carrallanger Teleport"),
    ANNAKARL_TELEPORT(Spellbook.ANCIENT, 90, "Annakarl Teleport"),
    GHORROCK_TELEPORT(Spellbook.ANCIENT, 96, "Ghorrock Teleport"),
    MOONCLAN_TELEPORT(Spellbook.LUNAR, 69, "Moonclan Teleport"),
    WATERBIRTH_TELEPORT(Spellbook.LUNAR, 72, "Waterbirth Teleport"),
    BARBARIAN_TELEPORT(Spellbook.LUNAR, 75, "Barbarian Teleport"),
    KHAZARD_TELEPORT(Spellbook.LUNAR, 78, "Khazard Teleport"),
    FISHING_GUILD_TELEPORT(Spellbook.LUNAR, 85, "Fishing Guild Teleport"),
    CATHERBY_TELEPORT(Spellbook.LUNAR, 87, "Catherby Teleport"),
    ICE_PLATEAU_TELEPORT(Spellbook.LUNAR, 89, "Ice Plateau Teleport"),
    ARCEUUS_LIBRARY_TELEPORT(Spellbook.ARCEUUS, 6, "Arceuus Library Teleport"),
    DRAYNOR_MANOR_TELEPORT(Spellbook.ARCEUUS, 17, "Draynor Manor Teleport"),
    BATTLEFRONT_TELEPORT(Spellbook.ARCEUUS, 23, "Battlefront Teleport"),
    MIND_ALTAR_TELEPORT(Spellbook.ARCEUUS, 28, "Mind Altar Teleport"),
    SALVE_GRAVEYARD_TELEPORT(Spellbook.ARCEUUS, 40, "Salve Graveyard Teleport"),
    FENKENSTRAINS_CASTLE_TELEPORT(Spellbook.ARCEUUS, 48, "Fenkenstrains Castle Teleport"),
    WEST_ARDOUGNE_TELEPORT(Spellbook.ARCEUUS, 61, "West Ardougne Teleport"),
    HARMONY_ISLAND_TELEPORT(Spellbook.ARCEUUS, 65, "Harmony Island Teleport"),
    CEMETERY_TELEPORT(Spellbook.ARCEUUS, 71, "Cemetery Teleport"),
    BARROWS_TELEPORT(Spellbook.ARCEUUS, 83, "Barrows Teleport"),
    APE_ATOLL_DUNGEON_TELEPORT(Spellbook.ARCEUUS, 90, "Ape Atoll Dungeon Teleport");

    private final Spellbook spellbook;
    private final int requiredMagicLevel;
    private final String displayName;

    TeleportSpell(Spellbook spellbook, int requiredMagicLevel, String displayName) {
        this.spellbook = spellbook;
        this.requiredMagicLevel = requiredMagicLevel;
        this.displayName = displayName;
    }

    @Getter
    public enum Spellbook {
        STANDARD(0),
        ANCIENT(1),
        LUNAR(2),
        ARCEUUS(3);

        private final int varbitValue;

        Spellbook(int varbitValue) {
            this.varbitValue = varbitValue;
        }
    }
}
