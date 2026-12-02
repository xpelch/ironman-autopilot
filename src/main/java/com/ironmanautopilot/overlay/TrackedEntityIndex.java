package com.ironmanautopilot.overlay;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class TrackedEntityIndex<Entity> {
    private final ConcurrentHashMap<Integer, Set<Entity>> entitiesById = new ConcurrentHashMap<>();

    TrackedEntityIndex(Set<Integer> referencedIds) {
        for (int entityId : referencedIds) {
            entitiesById.put(entityId, ConcurrentHashMap.newKeySet());
        }
    }

    void add(int entityId, Entity entity) {
        Set<Entity> entities = entitiesById.get(entityId);

        if (entities != null && entity != null) {
            entities.add(entity);
        }
    }

    void remove(int entityId, Entity entity) {
        Set<Entity> entities = entitiesById.get(entityId);

        if (entities != null && entity != null) {
            entities.remove(entity);
        }
    }

    List<Entity> findByIds(Collection<Integer> entityIds) {
        if (entityIds.isEmpty()) {
            return List.of();
        }

        List<Entity> matches = new ArrayList<>();

        for (int entityId : new LinkedHashSet<>(entityIds)) {
            Set<Entity> entities = entitiesById.get(entityId);

            if (entities != null) {
                matches.addAll(entities);
            }
        }

        return matches;
    }

    List<Entity> snapshot() {
        return findByIds(entitiesById.keySet());
    }

    void clear() {
        entitiesById.values().forEach(Set::clear);
    }
}
