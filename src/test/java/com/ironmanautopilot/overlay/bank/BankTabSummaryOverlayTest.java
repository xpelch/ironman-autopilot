package com.ironmanautopilot.overlay.bank;

import static com.ironmanautopilot.TestFixtures.task;
import static com.ironmanautopilot.overlay.bank.BankTabTestFakes.menuClick;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.BankTabSessionFixture;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.FakeBankClient;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.FakeWidget;
import com.ironmanautopilot.overlay.bank.BankTabTestFakes.ToggleableConfig;
import com.ironmanautopilot.testsupport.RecordingGraphics;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.Map;
import java.util.function.IntUnaryOperator;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import org.junit.jupiter.api.Test;

final class BankTabSummaryOverlayTest {
    private static final Rectangle BANK_BOUNDS = new Rectangle(20, 40, 488, 300);

    @Test
    void render_tabActiveAndBankVisible_drawsStatusPillReturnsNullAndRestoresGraphicsState() {
        TaskDefinition activeTask = task("bank-summary")
                .recommendedItems(List.of(
                        new ItemRequirement(ItemID.COINS, 100, "Coins"),
                        new ItemRequirement(ItemID.BRONZE_AXE, 1, "Bronze axe"),
                        new ItemRequirement(ItemID.SPADE, 1, "Spade"),
                        new ItemRequirement(ItemID.ROPE, 2, "Rope"),
                        new ItemRequirement(ItemID.TINDERBOX, 1, "Tinderbox"),
                        new ItemRequirement(ItemID.BUCKET_EMPTY, 1, "Bucket")))
                .steps(List.of(StepDefinition.builder(StepType.NOTE, "Withdraw gear").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(
                activeTask,
                Map.of(ItemID.COINS, 100, ItemID.ROPE, 1),
                Map.of(),
                Map.of());
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.BRONZE_AXE, 1));

        FakeBankClient client = new FakeBankClient();
        FakeWidget universe = client.putWidget(
                InterfaceID.Bankmain.UNIVERSE,
                new FakeWidget(InterfaceID.Bankmain.UNIVERSE).withBounds(BANK_BOUNDS));
        AutopilotBankTabController controller = new AutopilotBankTabController(
                client.asClient(),
                new ToggleableConfig(),
                fixture.session,
                IntUnaryOperator.identity(),
                () -> { });
        activateBankTab(controller, universe);
        BankTabSummaryOverlay overlay = new BankTabSummaryOverlay(client.asClient(), controller);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            Font initialFont = new Font(Font.MONOSPACED, Font.BOLD, 17);
            Color initialColor = Color.MAGENTA;
            Stroke initialStroke = new BasicStroke(3.5f);
            graphics.graphics().setFont(initialFont);
            graphics.graphics().setColor(initialColor);
            graphics.graphics().setStroke(initialStroke);
            graphics.graphics().setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_OFF);
            graphics.graphics().setRenderingHint(
                    RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);

            Dimension renderedSize = overlay.render(graphics.graphics());

            assertNull(renderedSize);
            assertEquals(initialFont, graphics.graphics().getFont());
            assertEquals(initialColor, graphics.graphics().getColor());
            assertEquals(initialStroke, graphics.graphics().getStroke());
            assertEquals(
                    RenderingHints.VALUE_ANTIALIAS_OFF,
                    graphics.graphics().getRenderingHint(RenderingHints.KEY_ANTIALIASING));
            assertEquals(
                    RenderingHints.VALUE_TEXT_ANTIALIAS_OFF,
                    graphics.graphics().getRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING));
            assertEquals(1, graphics.fills().size());
            assertEquals(1, graphics.outlines().size());
            assertTrue(graphics.text().contains("In Bank: 1 \u00b7 Carried: 1 \u00b7 Missing: 4"));
            assertTrue(graphics.text().contains(
                    "Missing: Spade (0/1), Rope (1/2), Tinderbox (0/1) +1 more"));
        }
    }

    @Test
    void render_tabActiveWithNoMissingItems_drawsOnlyPrimarySummaryLine() {
        TaskDefinition activeTask = task("all-ready")
                .recommendedItems(List.of(
                        new ItemRequirement(ItemID.COINS, 50, "Coins"),
                        new ItemRequirement(ItemID.SPADE, 1, "Spade")))
                .steps(List.of(StepDefinition.builder(StepType.NOTE, "Head out").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(
                activeTask,
                Map.of(ItemID.COINS, 50),
                Map.of(),
                Map.of());
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.SPADE, 1));

        FakeBankClient client = new FakeBankClient();
        FakeWidget universe = client.putWidget(
                InterfaceID.Bankmain.UNIVERSE,
                new FakeWidget(InterfaceID.Bankmain.UNIVERSE).withBounds(BANK_BOUNDS));
        AutopilotBankTabController controller = new AutopilotBankTabController(
                client.asClient(),
                new ToggleableConfig(),
                fixture.session,
                IntUnaryOperator.identity(),
                () -> { });
        activateBankTab(controller, universe);
        BankTabSummaryOverlay overlay = new BankTabSummaryOverlay(client.asClient(), controller);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            Dimension renderedSize = overlay.render(graphics.graphics());

            assertNull(renderedSize);
            assertTrue(graphics.text().contains("In Bank: 1 \u00b7 Carried: 1 \u00b7 Missing: 0"));
            assertTrue(graphics.text().stream().noneMatch(line -> line.startsWith("Missing:")));
        }
    }

    @Test
    void render_longMissingPillInTightViewport_clampsInsideCanvasAndAvoidsToggleButton() {
        TaskDefinition activeTask = task("long-missing")
                .recommendedItems(List.of(
                        new ItemRequirement(ItemID.SPADE, 1, "Super Long Excavation Spade Name"),
                        new ItemRequirement(ItemID.ROPE, 1, "Extraordinarily Long Climbing Rope"),
                        new ItemRequirement(ItemID.TINDERBOX, 1, "Ceremonial Masterwork Tinderbox"),
                        new ItemRequirement(ItemID.BUCKET_EMPTY, 1, "Overflow Bucket")))
                .steps(List.of(StepDefinition.builder(StepType.NOTE, "Prepare").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(activeTask);
        fixture.publishInitialSnapshot();

        Rectangle fixedBankBounds = new Rectangle(12, 4, 488, 330);
        Rectangle toggleButtonBounds = new Rectangle(
                fixedBankBounds.x + AutopilotBankTabController.BUTTON_LEFT,
                fixedBankBounds.y + AutopilotBankTabController.BUTTON_TOP,
                AutopilotBankTabController.BUTTON_WIDTH,
                AutopilotBankTabController.BUTTON_HEIGHT);

        FakeBankClient client = new FakeBankClient();
        client.setCanvasSize(512, 503);
        FakeWidget universe = client.putWidget(
                InterfaceID.Bankmain.UNIVERSE,
                new FakeWidget(InterfaceID.Bankmain.UNIVERSE).withBounds(fixedBankBounds));
        AutopilotBankTabController controller = new AutopilotBankTabController(
                client.asClient(),
                new ToggleableConfig(),
                fixture.session,
                IntUnaryOperator.identity(),
                () -> { });
        activateBankTab(controller, universe);
        BankTabSummaryOverlay overlay = new BankTabSummaryOverlay(client.asClient(), controller);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            Rectangle2D pillBounds = graphics.fills().get(0).getBounds2D();

            assertTrue(pillBounds.getX() >= 4.0);
            assertTrue(pillBounds.getY() >= 4.0);
            assertFalse(pillBounds.intersects(toggleButtonBounds));
        }

        client.setCanvasSize(512, 336);
        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            Rectangle2D crampedPillBounds = graphics.fills().get(0).getBounds2D();

            assertTrue(crampedPillBounds.getX() >= 4.0);
            assertTrue(crampedPillBounds.getY() >= fixedBankBounds.y
                    + AutopilotBankTabController.BUTTON_TOP
                    + AutopilotBankTabController.BUTTON_HEIGHT);
            assertFalse(crampedPillBounds.intersects(toggleButtonBounds));
        }
    }

    @Test
    void render_tabInactiveOrBankHidden_drawsNothing() {
        TaskDefinition activeTask = task("hidden-check")
                .recommendedItems(List.of(new ItemRequirement(ItemID.COINS, 50, "Coins")))
                .steps(List.of(StepDefinition.builder(StepType.NOTE, "Check").build()))
                .build();
        BankTabSessionFixture fixture = new BankTabSessionFixture(activeTask);
        fixture.publishInitialSnapshot();
        fixture.syncBank(Map.of(ItemID.COINS, 100));

        FakeBankClient client = new FakeBankClient();
        FakeWidget universe = client.putWidget(
                InterfaceID.Bankmain.UNIVERSE,
                new FakeWidget(InterfaceID.Bankmain.UNIVERSE).withBounds(BANK_BOUNDS));
        AutopilotBankTabController controller = new AutopilotBankTabController(
                client.asClient(),
                new ToggleableConfig(),
                fixture.session,
                IntUnaryOperator.identity(),
                () -> { });
        WidgetLoaded loaded = new WidgetLoaded();
        loaded.setGroupId(InterfaceID.BANKMAIN);
        controller.onWidgetLoaded(loaded);
        BankTabSummaryOverlay overlay = new BankTabSummaryOverlay(client.asClient(), controller);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.text().isEmpty());
        }

        FakeWidget toggleWidget = universe.children().get(1);
        controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));
        universe.withHidden(true);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.text().isEmpty());
        }

        client.removeWidget(InterfaceID.Bankmain.UNIVERSE);

        try (RecordingGraphics graphics = new RecordingGraphics()) {
            assertNull(overlay.render(graphics.graphics()));
            assertTrue(graphics.fills().isEmpty());
            assertTrue(graphics.text().isEmpty());
        }
    }

    private static void activateBankTab(AutopilotBankTabController controller, FakeWidget universe) {
        WidgetLoaded loaded = new WidgetLoaded();
        loaded.setGroupId(InterfaceID.BANKMAIN);
        controller.onWidgetLoaded(loaded);
        FakeWidget toggleWidget = universe.children().get(1);
        controller.onMenuOptionClicked(
                menuClick(toggleWidget.asWidget(), AutopilotBankTabController.ACTION_VIEW_TAB, 1, InterfaceID.Bankmain.UNIVERSE));
    }
}
