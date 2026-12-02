package com.ironmanautopilot.ui.model;

import java.util.Objects;
import lombok.Value;
import net.runelite.api.Skill;

@Value
public class SkillProgressViewModel {
    private static final int MAX_PERCENT = 100;

    Skill skill;
    String skillName;
    int currentLevel;
    int targetLevel;
    int percent;
    String label;

    public SkillProgressViewModel(Skill skill, int currentLevel, int targetLevel) {
        this.skill = Objects.requireNonNull(skill, "skill");
        skillName = skill.getName();
        this.currentLevel = currentLevel;
        this.targetLevel = targetLevel;
        percent = targetLevel > 0
            ? (int) Math.max(0, Math.min(MAX_PERCENT, (long) currentLevel * MAX_PERCENT / targetLevel))
            : 0;
        label = currentLevel + " / " + targetLevel;
    }
}
