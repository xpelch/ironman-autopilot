package com.ironmanautopilot.overlay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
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
                index.findByDistinctIds(List.of(npcId)));
    }

    @Test
    void remove_sameIdDifferentEntities_removesOnlyDespawnedEntity() {
        index.add(BANKER, "first");
        index.add(BANKER, "second");
        assertEquals(Set.of("first", "second"), Set.copyOf(index.findByDistinctIds(List.of(BANKER))));

        index.remove(BANKER, "first");

        assertEquals(List.of("second"), index.findByDistinctIds(List.of(BANKER)));
    }

    @Test
    void findByDistinctIds_stepWithRepeatedIds_preservesFirstRequestedIdOrder() {
        index.add(NpcID.BOB, "shopkeeper");
        index.add(BANKER, "banker");
        index.add(BANKER, "banker");

        StepDefinition step = StepDefinition.builder(StepType.TALK_TO_NPC, "Talk to a guide")
                .npcIds(List.of(BANKER, NpcID.GOBLIN, NpcID.BOB, BANKER)).build();

        List<String> matches = index.findByDistinctIds(step.getNpcIds());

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

        assertTrue(index.findByDistinctIds(List.of(NpcID.BOB, BANKER)).isEmpty());
        index.add(BANKER, "new banker");
        assertEquals(List.of("new banker"), index.findByDistinctIds(List.of(BANKER)));
    }
}
