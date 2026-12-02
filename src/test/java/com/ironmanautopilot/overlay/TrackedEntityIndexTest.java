package com.ironmanautopilot.overlay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.runelite.api.gameval.NpcID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

public final class TrackedEntityIndexTest {
    private static final int BANKER = NpcID.BANKER1;

    private final TrackedEntityIndex<String> index =
            new TrackedEntityIndex<>(Set.of(NpcID.BOB, BANKER));

    @ParameterizedTest
    @ValueSource(ints = {NpcID.BOB, BANKER, NpcID.GOBLIN})
    void add_npcId_onlyTracksReferencedIds(int npcId) {
        index.add(npcId, "nearby");

        assertEquals(
                npcId == NpcID.GOBLIN ? List.of() : List.of("nearby"),
                index.findByIds(List.of(npcId)));
    }

    @Test
    void remove_sameIdDifferentEntities_removesOnlyDespawnedEntity() {
        index.add(BANKER, "first");
        index.add(BANKER, "second");
        assertEquals(Set.of("first", "second"), Set.copyOf(index.findByIds(List.of(BANKER))));

        index.remove(BANKER, "first");

        assertEquals(List.of("second"), index.findByIds(List.of(BANKER)));
    }

    @Test
    void findByIds_repeatedIds_preservesFirstRequestedIdOrder() {
        index.add(NpcID.BOB, "shopkeeper");
        index.add(BANKER, "banker");
        index.add(BANKER, "banker");

        List<String> matches = index.findByIds(List.of(BANKER, NpcID.GOBLIN, NpcID.BOB, BANKER));

        assertEquals(List.of("banker", "shopkeeper"), matches);
    }

    @Test
    void snapshot_beforeClear_retainsPreviouslyTrackedEntities() {
        index.add(BANKER, "banker");
        List<String> beforeClear = index.snapshot();

        index.clear();

        assertEquals(List.of("banker"), beforeClear);
        assertTrue(index.snapshot().isEmpty());
    }

    @Test
    void clear_existingEntities_emptiesAllBucketsAndAllowsNewSpawns() {
        index.add(BANKER, "banker");
        index.add(NpcID.BOB, "shopkeeper");

        index.clear();

        assertTrue(index.findByIds(List.of(NpcID.BOB, BANKER)).isEmpty());
        index.add(BANKER, "new banker");
        assertEquals(List.of("new banker"), index.findByIds(List.of(BANKER)));
    }
}
