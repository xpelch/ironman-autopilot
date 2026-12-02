package com.ironmanautopilot.testsupport;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Iterator;
import java.util.Map;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Scene;
import net.runelite.api.Tile;

public final class RuneLiteFakes {
    private RuneLiteFakes() {
    }

    public static ItemContainer itemContainer(Item... items) {
        ItemContainer container = mock(ItemContainer.class);
        when(container.getItems()).thenAnswer(invocation -> items.clone());
        return container;
    }

    public static Scene scene(Tile[][][] tiles) {
        Scene scene = mock(Scene.class);
        when(scene.getTiles()).thenReturn(tiles);
        return scene;
    }

    public static <Entity> IndexedObjectSet<Entity> indexed(Map<Integer, Entity> entities) {
        return new IndexedObjectSet<Entity>() {
            @Override
            public Entity byIndex(int index) {
                return entities.get(index);
            }

            @Override
            public Iterator<Entity> iterator() {
                return entities.values().iterator();
            }
        };
    }
}
