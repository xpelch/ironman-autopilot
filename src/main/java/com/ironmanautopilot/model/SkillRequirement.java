package com.ironmanautopilot.model;

import java.util.Objects;
import lombok.Getter;
import net.runelite.api.Skill;

@Getter
public final class SkillRequirement implements Requirement {
    private final Skill skill;
    private final int level;

    public SkillRequirement(Skill skill, int level) {
        this.skill = Objects.requireNonNull(skill, "skill");
        this.level = level;
    }

    @Override
    public RequirementType getType() {
        return RequirementType.SKILL;
    }
}
