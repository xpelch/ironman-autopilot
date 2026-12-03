package com.ironmanautopilot.model;

import com.ironmanautopilot.state.AccountState;
import lombok.Getter;
import net.runelite.api.Experience;
import net.runelite.api.Skill;

@Getter
public final class CombatLevelRequirement implements Requirement {
    private static final int MIN_COMBAT_LEVEL = 3;
    private static final int MIN_HITPOINTS_LEVEL = 10;

    private final int level;

    public CombatLevelRequirement(int level) {
        if (level < MIN_COMBAT_LEVEL || level > Experience.MAX_COMBAT_LEVEL) {
            throw new IllegalArgumentException(
                "Combat level must be between " + MIN_COMBAT_LEVEL + " and " + Experience.MAX_COMBAT_LEVEL);
        }

        this.level = level;
    }

    public int currentLevel(AccountState state) {
        return Experience.getCombatLevel(
            state.getSkillLevel(Skill.ATTACK),
            state.getSkillLevel(Skill.STRENGTH),
            state.getSkillLevel(Skill.DEFENCE),
            Math.max(MIN_HITPOINTS_LEVEL, state.getSkillLevel(Skill.HITPOINTS)),
            state.getSkillLevel(Skill.MAGIC),
            state.getSkillLevel(Skill.RANGED),
            state.getSkillLevel(Skill.PRAYER));
    }

    @Override
    public RequirementType getType() {
        return RequirementType.COMBAT_LEVEL;
    }
}
