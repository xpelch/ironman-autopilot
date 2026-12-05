package com.ironmanautopilot.overlay.highlight;

import com.ironmanautopilot.model.TeleportSpell;
import java.util.Objects;
import net.runelite.api.gameval.InterfaceID;

public final class TeleportSpellWidgets {
    private TeleportSpellWidgets() {
    }

    public static int componentId(TeleportSpell spell) {
        Objects.requireNonNull(spell, "spell");

        switch (spell) {
            case HOME_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_HOME_STANDARD;
            case VARROCK_TELEPORT:
                return InterfaceID.MagicSpellbook.VARROCK_TELEPORT;
            case LUMBRIDGE_TELEPORT:
                return InterfaceID.MagicSpellbook.LUMBRIDGE_TELEPORT;
            case FALADOR_TELEPORT:
                return InterfaceID.MagicSpellbook.FALADOR_TELEPORT;
            case TELEPORT_TO_HOUSE:
                return InterfaceID.MagicSpellbook.TELEPORT_TO_YOUR_HOUSE;
            case CAMELOT_TELEPORT:
                return InterfaceID.MagicSpellbook.CAMELOT_TELEPORT;
            case KOUREND_CASTLE_TELEPORT:
                return InterfaceID.MagicSpellbook.KOUREND_TELEPORT;
            case ARDOUGNE_TELEPORT:
                return InterfaceID.MagicSpellbook.ARDOUGNE_TELEPORT;
            case CIVITAS_ILLA_FORTIS_TELEPORT:
                return InterfaceID.MagicSpellbook.FORTIS_TELEPORT;
            case WATCHTOWER_TELEPORT:
                return InterfaceID.MagicSpellbook.WATCHTOWER_TELEPORT;
            case TROLLHEIM_TELEPORT:
                return InterfaceID.MagicSpellbook.TROLLHEIM_TELEPORT;
            case APE_ATOLL_TELEPORT:
                return InterfaceID.MagicSpellbook.APE_TELEPORT;
            case PADDEWWA_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT1;
            case SENNTISTEN_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT2;
            case KHARYRLL_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT3;
            case LASSAR_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT4;
            case DAREEYAK_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT5;
            case CARRALLANGER_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT6;
            case ANNAKARL_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT7;
            case GHORROCK_TELEPORT:
                return InterfaceID.MagicSpellbook.ZAROSTELEPORT8;
            case MOONCLAN_TELEPORT:
                return InterfaceID.MagicSpellbook.TELE_MOONCLAN;
            case WATERBIRTH_TELEPORT:
                return InterfaceID.MagicSpellbook.TELE_WATERBIRTH;
            case BARBARIAN_TELEPORT:
                return InterfaceID.MagicSpellbook.TELE_BARB_OUT;
            case KHAZARD_TELEPORT:
                return InterfaceID.MagicSpellbook.TELE_KHAZARD;
            case FISHING_GUILD_TELEPORT:
                return InterfaceID.MagicSpellbook.TELE_FISH;
            case CATHERBY_TELEPORT:
                return InterfaceID.MagicSpellbook.TELE_CATHER;
            case ICE_PLATEAU_TELEPORT:
                return InterfaceID.MagicSpellbook.TELE_GHORROCK;
            case ARCEUUS_LIBRARY_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_ARCEUUS_LIBRARY;
            case DRAYNOR_MANOR_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_DRAYNOR_MANOR;
            case BATTLEFRONT_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_BATTLEFRONT;
            case MIND_ALTAR_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_MIND_ALTAR;
            case SALVE_GRAVEYARD_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_SALVE_GRAVEYARD;
            case FENKENSTRAINS_CASTLE_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_FENKENSTRAIN_CASTLE;
            case WEST_ARDOUGNE_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_WEST_ARDOUGNE;
            case HARMONY_ISLAND_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_HARMONY_ISLAND;
            case CEMETERY_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_CEMETERY;
            case BARROWS_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_BARROWS;
            case APE_ATOLL_DUNGEON_TELEPORT:
                return InterfaceID.MagicSpellbook.TELEPORT_APE_ATOLL_DUNGEON;
            default:
                throw new IllegalArgumentException("Unsupported teleport spell: " + spell);
        }
    }
}
