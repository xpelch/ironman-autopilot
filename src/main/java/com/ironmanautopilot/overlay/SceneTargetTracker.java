package com.ironmanautopilot.overlay;

import com.ironmanautopilot.data.GuideCatalog;

import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.Tile;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;

import java.util.List;
import java.util.Set;

public final class SceneTargetTracker {
    private final TrackedEntityIndex<NPC> npcs;
    private final TrackedEntityIndex<TileObject> objects;
    private List<NPC> previousNpcs = List.of();

    public SceneTargetTracker(GuideCatalog catalog) {
        npcs = new TrackedEntityIndex<>(catalog.getReferencedNpcIds());
        objects = new TrackedEntityIndex<>(catalog.getReferencedObjectIds());
    }

    public boolean onNpcSpawned(NPC npc) {
        return npc != null && npcs.add(npc.getId(), npc);
    }

    public boolean onNpcDespawned(NPC npc) {
        return npc != null && npcs.remove(npc.getId(), npc);
    }

    public boolean onNpcChanged(NPC npc, int previousNpcId) {
        boolean removed = npcs.remove(previousNpcId, npc);
        return onNpcSpawned(npc) || removed;
    }

    public boolean onTileObjectSpawned(TileObject object) {
        return object != null && objects.add(object.getId(), object);
    }

    public boolean onTileObjectDespawned(TileObject object) {
        return object != null && objects.remove(object.getId(), object);
    }

    public List<NPC> findNpcs(Set<Integer> npcIds) {
        return npcs.findByIds(npcIds);
    }

    public List<TileObject> findObjects(Set<Integer> objectIds) {
        return objects.findByIds(objectIds);
    }

    public void onRegionLoading() {
        // NPCs shared by adjacent regions can keep their index without another spawn event.
        previousNpcs = npcs.snapshot();
        npcs.clear();
        objects.clear();
    }

    public void onRegionLoaded(WorldView worldView) {
        if (worldView != null) {
            for (NPC npc : previousNpcs) {
                if (worldView.npcs().byIndex(npc.getIndex()) == npc) {
                    onNpcSpawned(npc);
                }
            }
        }

        previousNpcs = List.of();
    }

    public void clear() {
        previousNpcs = List.of();
        npcs.clear();
        objects.clear();
    }

    public void seed(WorldView worldView) {
        if (worldView == null) {
            return;
        }

        worldView.npcs().forEach(this::onNpcSpawned);

        for (Tile[][] plane : worldView.getScene().getTiles()) {
            for (Tile[] column : plane) {
                seedColumn(column);
            }
        }
    }

    private void seedColumn(Tile[] column) {
        for (Tile tile : column) {
            if (tile != null) {
                seedTile(tile);
                seedTile(tile.getBridge());
            }
        }
    }

    private void seedTile(Tile tile) {
        if (tile == null) {
            return;
        }

        onTileObjectSpawned(tile.getWallObject());
        onTileObjectSpawned(tile.getDecorativeObject());
        onTileObjectSpawned(tile.getGroundObject());

        for (GameObject object : tile.getGameObjects()) {
            onTileObjectSpawned(object);
        }
    }
}
