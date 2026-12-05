package com.ironmanautopilot.engine;

import static com.ironmanautopilot.TestFixtures.route;
import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class GuidancePhaseResolverTest {
    private static final WorldLocation TARGET = new WorldLocation(3200, 3200, 0);
    private static final StepDefinition TRAVEL_STEP = StepDefinition.builder(StepType.GO_TO, "Travel")
        .worldPoint(TARGET).build();

    @Test
    void resolve_phasePrecedence_respectsPauseHandoffAndBankPreparation() {
        StepDefinition withdraw = StepDefinition.builder(StepType.WITHDRAW_BANK, "Withdraw").worldPoint(TARGET).build();
        SessionViewSnapshot yielded = view(withdraw, QuestHandoffMode.IN_PROGRESS_HANDOFF, 10);

        assertEquals(GuidancePhase.INACTIVE, yielded.withGuidancePaused(true).resolveGuidancePhase());
        assertEquals(GuidancePhase.YIELDED_TO_QUEST_HELPER, yielded.resolveGuidancePhase());
        assertEquals(GuidancePhase.PREP, view(withdraw, QuestHandoffMode.NONE, 0).resolveGuidancePhase());
        assertEquals(GuidancePhase.PREP, view(TRAVEL_STEP, QuestHandoffMode.NONE, 10).resolveGuidancePhase());
        assertEquals(GuidancePhase.TRAVEL, view(TRAVEL_STEP, QuestHandoffMode.NONE, 0).resolveGuidancePhase());
    }

    @Test
    void resolve_locationlessStep_executes() {
        assertEquals(GuidancePhase.EXECUTE, view(StepDefinition.builder(StepType.NOTE, "Note").build(),
            QuestHandoffMode.NONE, 0).resolveGuidancePhase());
    }

    @Test
    void resolve_scenePredicateAndPlane_determineTravel() {
        SessionViewSnapshot initial = view(TRAVEL_STEP, QuestHandoffMode.NONE, 0);
        SessionViewSnapshot nearby = new SessionViewSnapshot(SessionPhase.SYNCED, initial.getAutopilotSnapshot(),
            AccountState.builder().playerLocation(new WorldLocation(3248, 3248, 0)).build());
        assertEquals(GuidancePhase.EXECUTE, nearby.resolveGuidancePhase());
        assertEquals(GuidancePhase.TRAVEL, nearby.resolveGuidancePhase(target -> false));
        assertEquals(GuidancePhase.EXECUTE, nearby.resolveGuidancePhase(target -> true));

        SessionViewSnapshot otherPlane = new SessionViewSnapshot(SessionPhase.SYNCED, initial.getAutopilotSnapshot(),
            AccountState.builder().playerLocation(new WorldLocation(3200, 3200, 1)).build());
        assertEquals(GuidancePhase.TRAVEL, otherPlane.resolveGuidancePhase(target -> true));
        assertEquals(GuidancePhase.TRAVEL, initial.resolveGuidancePhase(target -> true));
    }

    @Test
    void resolve_offlineOrNoSnapshot_inactive() {
        AccountState state = AccountState.builder().build();
        assertEquals(GuidancePhase.INACTIVE, new SessionViewSnapshot(SessionPhase.OFFLINE, Optional.empty(), state)
            .resolveGuidancePhase());
        assertEquals(GuidancePhase.INACTIVE, new SessionViewSnapshot(SessionPhase.SYNCED, Optional.empty(), state)
            .resolveGuidancePhase());
    }

    @Test
    void resolve_emptyActiveStep_returnsInactive() {
        AutopilotSnapshot completedSnapshot = new AutopilotSnapshot.Builder(
            route("route", "task"), List.of(), Optional.empty()).build();
        SessionViewSnapshot view = new SessionViewSnapshot(
            SessionPhase.SYNCED, Optional.of(completedSnapshot), AccountState.builder().build());

        assertEquals(GuidancePhase.INACTIVE, GuidancePhaseResolver.resolve(view));
        assertEquals(GuidancePhase.INACTIVE, GuidancePhaseResolver.resolve(view, target -> true));
    }

    @Test
    void resolve_nullArguments_throwsNullPointerException() {
        SessionViewSnapshot validView = view(TRAVEL_STEP, QuestHandoffMode.NONE, 0);

        assertThrows(NullPointerException.class, () -> GuidancePhaseResolver.resolve(null));
        assertThrows(NullPointerException.class, () -> GuidancePhaseResolver.resolve(null, target -> true));
        assertThrows(NullPointerException.class, () -> GuidancePhaseResolver.resolve(validView, null));
    }

    private static SessionViewSnapshot view(StepDefinition step, QuestHandoffMode handoff, int bankQuantity) {
        AutopilotSnapshot snapshot = new AutopilotSnapshot.Builder(route("route", "task"), List.of(),
            Optional.of(task("task").steps(List.of(step)).build()))
            .activeStepIndex(0).questHandoffMode(handoff)
            .missingItems(List.of(new MissingItem(new ItemRequirement(995, 10, "Coins"), 0, bankQuantity)))
            .build();
        return new SessionViewSnapshot(SessionPhase.SYNCED, Optional.of(snapshot), AccountState.builder().build());
    }
}
