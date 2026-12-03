package com.ironmanautopilot.model;

import java.util.HashSet;
import java.util.List;
import java.util.function.ToIntFunction;
import lombok.Getter;
import net.runelite.api.Skill;

@Getter
public final class CombinedSkillRequirement implements Requirement {
    private static final int MIN_SKILL_COUNT = 2;
    private static final int MAX_SKILL_LEVEL = 99;

    private final List<Skill> skills;
    private final int level;

    public CombinedSkillRequirement(List<Skill> skills, int level) {
        this.skills = List.copyOf(skills);
        int skillCount = this.skills.size();
        if (skillCount < MIN_SKILL_COUNT || new HashSet<>(this.skills).size() != skillCount) {
            throw new IllegalArgumentException("Combined skill requirement needs at least two distinct skills");
        }
        if (level < skillCount || level > skillCount * MAX_SKILL_LEVEL) {
            throw new IllegalArgumentException("Combined skill level is outside the possible range");
        }
        this.level = level;
    }

    public int currentLevel(ToIntFunction<Skill> skillLevel) {
        return skills.stream().mapToInt(skillLevel).sum();
    }

    @Override
    public RequirementType getType() {
        return RequirementType.COMBINED_SKILL;
    }
}
