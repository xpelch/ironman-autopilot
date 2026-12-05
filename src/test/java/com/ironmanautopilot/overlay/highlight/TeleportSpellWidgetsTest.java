package com.ironmanautopilot.overlay.highlight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.TeleportSpell;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.gameval.InterfaceID;
import org.junit.jupiter.api.Test;

final class TeleportSpellWidgetsTest {
    @Test
    void componentId_everyTeleportSpell_mapsToUniqueNonZeroComponentId() {
        Set<Integer> seenComponentIds = new HashSet<>();

        for (TeleportSpell spell : TeleportSpell.values()) {
            int componentId = TeleportSpellWidgets.componentId(spell);

            assertNotEquals(0, componentId, () -> "Component ID must be non-zero for " + spell);
            assertTrue(seenComponentIds.add(componentId), () -> "Duplicate component ID for " + spell);
        }

        assertEquals(TeleportSpell.values().length, seenComponentIds.size());
    }

    @Test
    void componentId_representativeSpellbooks_matchRuneLiteInterfaceConstants() {
        assertEquals(
            InterfaceID.MagicSpellbook.TELEPORT_HOME_STANDARD,
            TeleportSpellWidgets.componentId(TeleportSpell.HOME_TELEPORT));
        assertEquals(
            InterfaceID.MagicSpellbook.FORTIS_TELEPORT,
            TeleportSpellWidgets.componentId(TeleportSpell.CIVITAS_ILLA_FORTIS_TELEPORT));
        assertEquals(
            InterfaceID.MagicSpellbook.ZAROSTELEPORT3,
            TeleportSpellWidgets.componentId(TeleportSpell.KHARYRLL_TELEPORT));
        assertEquals(
            InterfaceID.MagicSpellbook.TELE_GHORROCK,
            TeleportSpellWidgets.componentId(TeleportSpell.ICE_PLATEAU_TELEPORT));
        assertEquals(
            InterfaceID.MagicSpellbook.TELEPORT_FENKENSTRAIN_CASTLE,
            TeleportSpellWidgets.componentId(TeleportSpell.FENKENSTRAINS_CASTLE_TELEPORT));
        assertEquals(
            InterfaceID.MagicSpellbook.TELEPORT_BARROWS,
            TeleportSpellWidgets.componentId(TeleportSpell.BARROWS_TELEPORT));
    }

    @Test
    void componentId_nullSpell_throwsNullPointerException() {
        assertThrows(NullPointerException.class, () -> TeleportSpellWidgets.componentId(null));
    }
}
