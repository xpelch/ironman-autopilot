package com.ironmanautopilot.overlay;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.MissingItem;
import com.ironmanautopilot.model.ItemRequirement;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.state.AccountState;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Getter
public final class StepHudModel {
    private static final int MAX_DISPLAYED_MISSING_ITEMS = 4;

    private final String header = "Ironman Autopilot";
    private final String taskTitle;
    private final String stepText;
    private final Optional<String> hintLine;
    private final List<String> missingItemLines;
    private final boolean showBankSyncNotice;

    private StepHudModel(AutopilotSnapshot snapshot, AccountState accountState) {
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
        hintLine = activeStep.flatMap(step -> getHint(step, accountState));
        missingItemLines = formatMissingItems(snapshot.getMissingItems());
        showBankSyncNotice = !accountState.hasBankSnapshot() && !missingItemLines.isEmpty();
    }

    public static StepHudModel from(AutopilotSnapshot snapshot, AccountState accountState) {
        return new StepHudModel(
                Objects.requireNonNull(snapshot, "snapshot"),
                Objects.requireNonNull(accountState, "accountState"));
    }

    private static Optional<String> getHint(StepDefinition step, AccountState accountState) {
        switch (step.getType()) {
            case DO_QUEST:
                return Optional.of("Follow in Quest Helper");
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
