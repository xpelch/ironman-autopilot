package com.ironmanautopilot.overlay;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPoint;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import org.junit.jupiter.api.Test;

final class WorldMapPinControllerTest {
    private static final WorldLocation DESTINATION = new WorldLocation(3200, 3200, 0);
    private final OverlaySessionFixture fixture = new OverlaySessionFixture(task("travel").steps(List.of(
        step("First step", DESTINATION), step("Second step", DESTINATION),
        step("Second step", new WorldLocation(3201, 3200, 0)))).build());
    private final List<WorldMapPoint> pins = new ArrayList<>();
    private final BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    private final WorldMapPointManager manager = mock(WorldMapPointManager.class);
    private final WorldMapPinController controller = new WorldMapPinController(manager, icon);

    WorldMapPinControllerTest() {
        doAnswer(call -> pins.add(call.getArgument(0))).when(manager).add(any());
        doAnswer(call -> pins.removeIf(call.getArgument(0))).when(manager).removeIf(any());
        fixture.publishInitialSnapshot();
    }

    @Test
    void sync_destination_maintainsSingleTaggedPin() {
        sync();
        WorldMapPoint pin = pins.get(0);

        sync();

        assertEquals(1, pins.size());
        assertSame(pin, pins.get(0));
        assertSame(icon, pin.getImage());
        assertEquals(new WorldPoint(3200, 3200, 0), pin.getWorldPoint());
        assertEquals("Task travel — First step", pin.getTooltip());
        assertEquals("Ironman Autopilot", pin.getName());
        assertTrue(pin.isSnapToEdge());
        assertTrue(pin.isJumpOnClick());
    }

    @Test
    void sync_tooltipThenDestinationChanges_replacesPin() {
        sync();
        WorldMapPoint first = pins.get(0);
        fixture.session.advanceStep("travel", 0);
        sync();
        WorldMapPoint second = pins.get(0);
        assertNotSame(first, second);
        assertEquals(first.getWorldPoint(), second.getWorldPoint());
        assertEquals("Task travel — Second step", second.getTooltip());
        fixture.session.advanceStep("travel", 1);

        sync();

        assertEquals(1, pins.size());
        assertNotSame(second, pins.get(0));
        assertEquals(second.getTooltip(), pins.get(0).getTooltip());
        assertEquals(new WorldPoint(3201, 3200, 0), pins.get(0).getWorldPoint());
    }

    @Test
    void clear_equalForeignPin_removesOnlyOwnedInstance() {
        sync();
        WorldMapPoint owned = pins.get(0);
        WorldMapPoint foreign = new WorldMapPoint(owned.getWorldPoint(), icon);
        foreign.setName(owned.getName());
        foreign.setTooltip(owned.getTooltip());
        foreign.setSnapToEdge(true);
        foreign.setJumpOnClick(true);
        assertEquals(owned, foreign);
        pins.add(0, foreign);

        controller.clear();

        assertEquals(1, pins.size());
        assertSame(foreign, pins.get(0));
    }

    @Test
    void sync_disabled_removesPinAndReenableRestores() {
        sync();

        controller.sync(fixture.session.getViewSnapshot(), false);
        assertTrue(pins.isEmpty());
        sync();

        assertEquals(1, pins.size());
    }

    @Test
    void updateIcons_activePin_replacesPinAndEdgeSnapIconsLive() {
        BufferedImage helmPin = new BufferedImage(24, 30, BufferedImage.TYPE_INT_ARGB);
        BufferedImage helmEdge = new BufferedImage(18, 18, BufferedImage.TYPE_INT_ARGB);
        sync();
        WorldMapPoint pin = pins.get(0);

        controller.updateIcons(helmPin, helmEdge);

        assertSame(helmPin, pin.getImage());
        pin.onEdgeSnap();
        assertSame(helmEdge, pin.getImage());
        pin.onEdgeUnsnap();
        assertSame(helmPin, pin.getImage());
    }

    private void sync() {
        controller.sync(fixture.session.getViewSnapshot(), true);
    }

    private static StepDefinition step(String description, WorldLocation destination) {
        return StepDefinition.builder(StepType.GO_TO, description).worldPoint(destination).build();
    }
}
