package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.engine.AutopilotSnapshot;
import com.ironmanautopilot.engine.QuestHandoffMode;
import com.ironmanautopilot.model.StepDefinition;
import com.ironmanautopilot.model.StepType;
import com.ironmanautopilot.state.AccountState;
import java.util.List;
import java.util.Optional;
import lombok.Value;

@Value
public class StepRowViewModel {
    int index;
    StepRowStatus status;
    String description;
    Optional<SkillProgressViewModel> skillProgress;
    QuestHandoffMode questHandoffMode;
    Optional<String> locationHint;
    List<String> tips;
    List<String> dialogHints;

    StepRowViewModel(int index, AutopilotSnapshot snapshot, AccountState state) {
        StepDefinition step = snapshot.getActiveTask().orElseThrow().getSteps().get(index);

        this.index = index;
        status = statusFor(index, snapshot.getActiveStepIndex());
        description = step.getDescription();
        skillProgress = status == StepRowStatus.CURRENT ? getSkillProgress(step, state) : Optional.empty();
        questHandoffMode = status == StepRowStatus.CURRENT ? snapshot.getQuestHandoffMode() : QuestHandoffMode.NONE;
        locationHint = step.getLocationHint();
        tips = step.getTips();
        dialogHints = step.getDialogHints();
    }

    public boolean isQuestHelperHandoff() {
        return status == StepRowStatus.CURRENT && questHandoffMode != QuestHandoffMode.NONE;
    }

    private static StepRowStatus statusFor(int index, int activeStepIndex) {
        if (activeStepIndex < 0 || index < activeStepIndex) {
            return StepRowStatus.DONE;
        }

        return index == activeStepIndex ? StepRowStatus.CURRENT : StepRowStatus.UPCOMING;
    }

    private static Optional<SkillProgressViewModel> getSkillProgress(StepDefinition step, AccountState state) {
        if (step.getType() != StepType.SKILL_UNTIL) {
            return Optional.empty();
        }

        return step.getSkill().map(skill -> new SkillProgressViewModel(
            skill,
            state.getSkillLevel(skill),
            step.getTargetLevel()));
    }
}
