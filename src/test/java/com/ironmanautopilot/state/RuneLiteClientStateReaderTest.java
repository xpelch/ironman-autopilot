package com.ironmanautopilot.state;

import static com.ironmanautopilot.testsupport.RuneLiteFakes.itemContainer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ironmanautopilot.model.WorldLocation;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.widgets.Widget;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

final class RuneLiteClientStateReaderTest {
    private final StateClient client = new StateClient();
    private final RuneLiteClientStateReader reader = new RuneLiteClientStateReader(client.mockClient);

    @Test
    void readItemContainer_unloaded_returnsAbsent() {
        assertEquals(Optional.empty(), reader.readItemContainer(InventoryID.INV));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void readItemContainer_emptyOrInvalidSlots_returnsPresentEmptyMap(boolean hasInvalidSlots) {
        Item[] slots = hasInvalidSlots
            ? new Item[] {new Item(-1, 5), new Item(ItemID.COINS, 0), new Item(ItemID.SPADE, -1)}
            : new Item[0];
        client.inventory = itemContainer(slots);

        assertEquals(Optional.of(Map.of()), reader.readItemContainer(InventoryID.INV));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(booleans = {true, false})
    void isBankOpen_bankWidget_returnsTrueOnlyWhenPresentAndVisible(Boolean hidden) {
        if (hidden != null) {
            Widget bankWindow = mock(Widget.class);
            when(bankWindow.isHidden()).thenReturn(hidden);
            client.bankWindow = bankWindow;
        }

        assertEquals(Boolean.FALSE.equals(hidden), reader.isBankOpen());
    }

    @Test
    void getPlayerLocation_withWorldPoint_preservesBothCoordinatesAndPlane() {
        client.player = playerAt(new WorldPoint(3210, 3425, 2));

        assertEquals(Optional.of(new WorldLocation(3210, 3425, 2)), reader.getPlayerLocation());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void getPlayerLocation_missingPlayerOrLocation_returnsAbsent(boolean hasPlayer) {
        client.player = hasPlayer ? playerAt(null) : null;

        assertEquals(Optional.empty(), reader.getPlayerLocation());
    }

    private static Player playerAt(WorldPoint location) {
        Player player = mock(Player.class);
        when(player.getWorldLocation()).thenReturn(location);
        return player;
    }

    private static final class StateClient {
        private final Client mockClient = mock(Client.class);
        private ItemContainer inventory;
        private Widget bankWindow;
        private Player player;

        private StateClient() {
            when(mockClient.getItemContainer(anyInt())).thenAnswer(invocation -> {
                int inventoryId = invocation.getArgument(0);
                assertEquals(InventoryID.INV, inventoryId);
                return inventory;
            });
            when(mockClient.getWidget(anyInt())).thenAnswer(invocation -> {
                int componentId = invocation.getArgument(0);
                assertEquals(InterfaceID.Bankmain.UNIVERSE, componentId);
                return bankWindow;
            });
            when(mockClient.getLocalPlayer()).thenAnswer(invocation -> player);
        }
    }
}
