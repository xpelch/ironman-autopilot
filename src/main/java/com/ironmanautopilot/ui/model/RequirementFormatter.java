package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.CombatLevelRequirement;
import com.ironmanautopilot.model.CombinedSkillRequirement;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.state.AccountState;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.NonNull;
import lombok.Value;
import net.runelite.api.Skill;

public final class RequirementFormatter {
    private RequirementFormatter() {
    }

    public static FormattedRequirement format(Requirement requirement, GuideCatalog catalog, AccountState state) {
        switch (requirement.getType()) {
            case SKILL:
                return formatSkill((SkillRequirement) requirement, state);
            case COMBAT_LEVEL:
                CombatLevelRequirement combat = (CombatLevelRequirement) requirement;
                return textOnly(formatLevel("Combat", combat.getLevel(), combat.currentLevel(state)));
            case COMBINED_SKILL:
                CombinedSkillRequirement combined = (CombinedSkillRequirement) requirement;
                String skillNames = combined.getSkills().stream().map(Skill::getName).collect(Collectors.joining(" + "));
                return textOnly(formatLevel(skillNames, combined.getLevel(), combined.currentLevel(state::getSkillLevel)));
            case ALL_QUESTS:
                return textOnly("Complete all current quests");
            case QUEST:
                return textOnly(formatQuest((QuestRequirement) requirement));
            case VARBIT:
                return textOnly(formatVarbit((VarbitRequirement) requirement));
            case VARP:
                VarpRequirement varp = (VarpRequirement) requirement;
                return textOnly("Varp " + varp.getVarpId() + " >= " + varp.getMinValue());
            case ITEM_INVENTORY:
                return textOnly(formatItem((ItemQuantityRequirement) requirement) + " (inv)");
            case ITEM_BANK:
                return textOnly(formatItem((ItemQuantityRequirement) requirement) + " (bank)");
            case ITEM_OWNED:
                return textOnly(formatItem((ItemQuantityRequirement) requirement));
            case TASK_COMPLETED:
                String taskId = ((TaskCompletedRequirement) requirement).getTaskId();
                return textOnly(catalog.findTask(taskId).map(TaskDefinition::getTitle).orElse(taskId));
            case MANUAL:
                return textOnly("Manual completion");
            case ALL_OF:
            case ANY_OF:
                return formatGroup(requirement, catalog, state);
            default:
                throw new IllegalArgumentException("Unsupported requirement: " + requirement.getType());
        }
    }

    private static String formatVarbit(VarbitRequirement requirement) {
        String name = "Varbit " + requirement.getVarbitId();
        int minValue = requirement.getMinValue();
        Integer maxValue = requirement.getMaxValue();

        if (maxValue == null) {
            return name + " >= " + minValue;
        }
        if (minValue == 0) {
            return name + " <= " + maxValue;
        }

        return name + " in [" + minValue + ".." + maxValue + "]";
    }

    private static FormattedRequirement formatSkill(SkillRequirement requirement, AccountState state) {
        Skill skill = requirement.getSkill();
        int currentLevel = state.getSkillLevel(skill);
        int targetLevel = requirement.getLevel();
        return new FormattedRequirement(formatLevel(skill.getName(), targetLevel, currentLevel), Optional.of(skill));
    }

    private static String formatLevel(String name, int targetLevel, int currentLevel) {
        String targetText = name + " " + targetLevel;
        return currentLevel >= targetLevel ? targetText : targetText + " (now " + currentLevel + ")";
    }

    private static String formatQuest(QuestRequirement requirement) {
        String name = requirement.getQuest().getName();

        switch (requirement.getState()) {
            case FINISHED:
                return name;
            case IN_PROGRESS:
                return name + " (In progress)";
            case NOT_STARTED:
                return name + " (Not started)";
            default:
                throw new IllegalArgumentException("Unsupported quest state: " + requirement.getState());
        }
    }

    private static String formatItem(ItemQuantityRequirement requirement) {
        return "Item #" + requirement.getItemId() + " x" + requirement.getQuantity();
    }

    private static FormattedRequirement formatGroup(Requirement requirement, GuideCatalog catalog, AccountState state) {
        boolean allRequired = requirement.getType() == RequirementType.ALL_OF;
        String separator = allRequired ? " and " : " or ";

        if (requirement.getConditions().isEmpty()) {
            return textOnly(allRequired ? "No requirements" : "No alternatives");
        }

        String group = requirement.getConditions().stream()
            .map(condition -> format(condition, catalog, state).getText())
            .collect(Collectors.joining(separator, "(", ")"));

        return textOnly(group);
    }

    private static FormattedRequirement textOnly(String text) {
        return new FormattedRequirement(text, Optional.empty());
    }

    @Value
    public static class FormattedRequirement {
        @NonNull String text;
        @NonNull Optional<Skill> skillIcon;
    }
}
