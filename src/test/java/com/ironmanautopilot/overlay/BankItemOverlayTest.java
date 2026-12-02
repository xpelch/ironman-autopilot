package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.Rectangle;
import java.util.List;
import java.util.Map;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.WidgetItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

final class BankItemOverlayTest {
    private static final Rectangle SLOT = new Rectangle(20, 30, 32, 28);

    private final OverlaySessionFixture fixture = new OverlaySessionFixture(
        task("coins").recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 100, "Coins"))).build(),
        Map.of(ItemID.COINS, 40));
    private final BankItemOverlay overlay = new BankItemOverlay(fixture.session);

    @Test
    void renderItemOverlay_missingCoins_outlinesSlotAndWritesShortage() {
        fixture.publishInitialSnapshot();
        WidgetItem coins = bankItem(ItemID.COINS);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.renderItemOverlay(graphics.graphics(), coins.getId(), coins);

            assertEquals(List.of(new Rectangle(20, 30, 31, 27)), graphics.outlines());
            assertEquals(List.of("x60", "x60"), graphics.text());
        }
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true"})
    void renderItemOverlay_unrelatedItemOrMissingSnapshot_drawsNothing(boolean hasSnapshot, boolean isMissingItem) {
        if (hasSnapshot) {
            fixture.publishInitialSnapshot();
        }
        WidgetItem item = bankItem(isMissingItem ? ItemID.COINS : ItemID.SPADE);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            overlay.renderItemOverlay(graphics.graphics(), item.getId(), item);

            assertTrue(graphics.outlines().isEmpty());
            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.text().isEmpty());
        }
    }

    private static WidgetItem bankItem(int itemId) {
        return new WidgetItem(itemId, 300, new Rectangle(SLOT), null, null);
    }
}
