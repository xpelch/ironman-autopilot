package com.ironmanautopilot.model;

import java.util.function.ToIntFunction;
import lombok.Getter;
import net.runelite.api.Skill;

@Getter
public final class CombatLevelRequirement implements Requirement {
    private static final int MIN_COMBAT_LEVEL = 3;
    private static final int MAX_COMBAT_LEVEL = 126;
    private static final int BASE_WEIGHT = 10;
    private static final int STYLE_WEIGHT = 13;
    private static final int WEIGHT_DIVISOR = 40;

    private final int level;

    public CombatLevelRequirement(int level) {
        if (level < MIN_COMBAT_LEVEL || level > MAX_COMBAT_LEVEL) {
            throw new IllegalArgumentException("Combat level must be between 3 and 126");
        }
        this.level = level;
    }

    public int currentLevel(ToIntFunction<Skill> skillLevel) {
        int base = skillLevel.applyAsInt(Skill.DEFENCE) + skillLevel.applyAsInt(Skill.HITPOINTS)
            + skillLevel.applyAsInt(Skill.PRAYER) / 2;
        int melee = skillLevel.applyAsInt(Skill.ATTACK) + skillLevel.applyAsInt(Skill.STRENGTH);
        int ranged = styleContribution(skillLevel.applyAsInt(Skill.RANGED));
        int magic = styleContribution(skillLevel.applyAsInt(Skill.MAGIC));
        int strongestStyle = Math.max(melee, Math.max(ranged, magic));

        return (BASE_WEIGHT * base + STYLE_WEIGHT * strongestStyle) / WEIGHT_DIVISOR;
    }

    private static int styleContribution(int level) {
        return level + level / 2;
    }

    @Override
    public RequirementType getType() {
        return RequirementType.COMBAT_LEVEL;
    }
}
