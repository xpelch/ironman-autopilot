package com.ironmanautopilot.overlay;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.GuidancePhase;
import com.ironmanautopilot.engine.MissingItem;
import com.ironmanautopilot.engine.QuestHandoffMode;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.WorldLocation;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.state.SessionPhase;
import com.ironmanautopilot.state.SessionViewSnapshot;

import lombok.Getter;
import lombok.Value;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Getter
public final class StepHudModel {
    private static final int MAX_DISPLAYED_MISSING_ITEMS = 4;
    private static final int MIN_ARRIVAL_RADIUS = 2;
    private static final int MAX_DISPLAYED_TRANSPORT_INSTRUCTIONS = 2;

    private final String header = "Ironman Autopilot";
    private final String taskTitle;
    private final GuidancePhase guidancePhase;
    private final String stepText;
    private final Optional<String> routeSummaryLine;
    private final Optional<String> hintLine;
    private final Optional<String> locationHint;
    private final Optional<String> firstTip;
    private final Optional<DistanceReadout> distanceReadout;
    private final List<String> missingItemLines;
    private final boolean showBankSyncNotice;

    private StepHudModel(AutopilotSnapshot snapshot, AccountState accountState,
            GuidancePhase guidancePhase, List<String> transportInstructions) {
        this.guidancePhase = Objects.requireNonNull(guidancePhase, "guidancePhase");
        Optional<StepDefinition> activeStep = snapshot.getActiveStep();
        boolean hasActiveTask = snapshot.getActiveTask().isPresent();
        taskTitle = snapshot.getActiveTask().map(TaskDefinition::getTitle).orElse("Route complete");
        stepText =
                activeStep
                        .map(StepDefinition::getDescription)
                        .orElse(
                                hasActiveTask
                                        ? "All steps done — mark complete"
                                        : "All tasks finished");
        routeSummaryLine = formatRouteSummary(guidancePhase, transportInstructions);
        hintLine = activeStep.flatMap(step -> getHint(step, accountState, snapshot.getQuestHandoffMode()));
        locationHint = activeStep.flatMap(StepDefinition::getLocationHint);
        firstTip = activeStep.flatMap(step -> step.getTips().stream().findFirst());
        distanceReadout = snapshot.getNavigationTarget().flatMap(target ->
            accountState.getPlayerLocation().map(player -> distanceReadout(player, target, activeStep.orElseThrow())));
        missingItemLines = formatMissingItems(snapshot.getMissingItems());
        showBankSyncNotice = !accountState.hasBankSnapshot() && !missingItemLines.isEmpty();
    }

    public static StepHudModel from(AutopilotSnapshot snapshot, AccountState accountState) {
        GuidancePhase phase = new SessionViewSnapshot(SessionPhase.SYNCED, Optional.of(snapshot), accountState)
            .resolveGuidancePhase();
        return from(snapshot, accountState, phase);
    }

    public static StepHudModel from(AutopilotSnapshot snapshot, AccountState accountState, GuidancePhase guidancePhase) {
        return from(snapshot, accountState, guidancePhase, List.of());
    }

    public static StepHudModel from(AutopilotSnapshot snapshot, AccountState accountState,
            GuidancePhase guidancePhase, List<String> transportInstructions) {
        return new StepHudModel(
                Objects.requireNonNull(snapshot, "snapshot"),
                Objects.requireNonNull(accountState, "accountState"),
                guidancePhase, transportInstructions);
    }

    private static Optional<String> formatRouteSummary(GuidancePhase guidancePhase, List<String> instructions) {
        if (guidancePhase != GuidancePhase.TRAVEL) {
            return Optional.empty();
        }

        String summary = instructions.stream()
            .filter(Objects::nonNull)
            .filter(instruction -> !instruction.isBlank())
            .map(String::trim)
            .limit(MAX_DISPLAYED_TRANSPORT_INSTRUCTIONS)
            .collect(Collectors.joining(" -> "));
        return summary.isEmpty() ? Optional.empty() : Optional.of("Route: " + summary);
    }

    private static DistanceReadout distanceReadout(WorldLocation player, WorldLocation target, StepDefinition step) {
        if (player.getPlane() != target.getPlane()) {
            return new DistanceReadout("Different plane", DistanceStatus.DIFFERENT_PLANE);
        }

        int distance = player.distanceTo(target);
        if (distance <= Math.max(step.getRadius(), MIN_ARRIVAL_RADIUS)) {
            return new DistanceReadout("Arrived", DistanceStatus.ARRIVED);
        }

        return new DistanceReadout(distance + " tiles away", DistanceStatus.AWAY);
    }

    public enum DistanceStatus {
        DIFFERENT_PLANE,
        ARRIVED,
        AWAY
    }

    @Value
    public static class DistanceReadout {
        String text;
        DistanceStatus status;
    }

    private static Optional<String> getHint(StepDefinition step, AccountState accountState, QuestHandoffMode handoffMode) {
        switch (step.getType()) {
            case DO_QUEST:
                return Optional.of(handoffMode == QuestHandoffMode.GO_TO_START
                    ? "Head to quest start, then follow in Quest Helper" : "Follow in Quest Helper");
            case SKILL_UNTIL:
                return step.getSkill()
                        .map(
                                skill ->
                                        "Progress: "
                                                + accountState.getSkillLevel(skill)
                                                + " / "
                                                + step.getTargetLevel()
                                                + " "
                                                + skill.getName());
            case GO_TO:
            case TALK_TO_NPC:
            case INTERACT_OBJECT:
            case WITHDRAW_BANK:
            case BUY_SHOP:
            case NOTE:
                return Optional.empty();
            default:
                throw new IllegalArgumentException("Unsupported step type: " + step.getType());
        }
    }

    private static List<String> formatMissingItems(List<MissingItem> missingItems) {
        int displayedCount = Math.min(missingItems.size(), MAX_DISPLAYED_MISSING_ITEMS);
        List<String> lines = new ArrayList<>();

        for (int index = 0; index < displayedCount; index++) {
            lines.add(formatMissingItem(missingItems.get(index)));
        }

        if (missingItems.size() > displayedCount) {
            lines.add("+" + (missingItems.size() - displayedCount) + " more");
        }

        return List.copyOf(lines);
    }

    private static String formatMissingItem(MissingItem missing) {
        ItemRequirement requirement = missing.getRequirement();
        String label = requirement.getLabel().orElseGet(() -> "Item #" + requirement.getItemId());

        return label
                + ": "
                + missing.getOwnedOnPersonQuantity()
                + "/"
                + requirement.getQuantity()
                + " (bank: "
                + missing.getBankQuantity()
                + ")";
    }
}
