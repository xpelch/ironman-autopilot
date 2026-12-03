package com.ironmanautopilot.engine;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.AllQuestsRequirement;
import com.ironmanautopilot.model.CombatLevelRequirement;
import com.ironmanautopilot.model.CombinedSkillRequirement;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.state.AccountState;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.runelite.api.QuestState;

public final class RequirementEvaluator {
    private final GuideCatalog catalog;

    public RequirementEvaluator(GuideCatalog catalog) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
    }

    public boolean isSatisfied(Requirement requirement, AccountState state) {
        return evaluate(requirement, state).isSatisfied();
    }

    public RequirementEvaluation evaluate(Requirement requirement, AccountState state) {
        return forState(state).evaluate(requirement);
    }

    public boolean isTaskCompleted(TaskDefinition task, AccountState state) {
        return forState(state).isTaskCompleted(task);
    }

    public boolean isTaskCompleted(String taskId, AccountState state) {
        return forState(state).isTaskCompleted(taskId);
    }

    public Evaluation forState(AccountState state) {
        return new Evaluation(catalog, Objects.requireNonNull(state, "state"));
    }

    public static final class Evaluation {
        private final GuideCatalog catalog;
        private final AccountState state;
        private final Map<String, Boolean> completionByTaskId = new HashMap<>();
        private final Set<String> visitingTaskIds = new HashSet<>();

        private Evaluation(GuideCatalog catalog, AccountState state) {
            this.catalog = catalog;
            this.state = state;
        }

        RequirementEvaluation evaluate(Requirement requirement) {
            return new RequirementEvaluation(findMissing(Objects.requireNonNull(requirement, "requirement")));
        }

        AccountState getAccountState() {
            return state;
        }

        public boolean isSatisfied(Requirement requirement) {
            return findMissing(requirement).isEmpty();
        }

        boolean isTaskSkipped(TaskDefinition task) {
            return state.isSkipped(task.getId());
        }

        boolean isTaskPending(TaskDefinition task) {
            return !isTaskSkipped(task) && !isTaskCompleted(task);
        }

        boolean isTaskCompleted(TaskDefinition task) {
            Objects.requireNonNull(task, "task");
            String taskId = task.getId();
            Boolean completed = completionByTaskId.get(taskId);

            if (completed != null) {
                return completed;
            }
            if (!visitingTaskIds.add(taskId)) {
                return false;
            }

            try {
                boolean satisfied = (!task.isRepeatable() && state.isManuallyCompleted(taskId))
                    || isSatisfied(task.getCompletion());
                completionByTaskId.put(taskId, satisfied);
                return satisfied;
            } finally {
                visitingTaskIds.remove(taskId);
            }
        }

        private boolean isTaskCompleted(String taskId) {
            Objects.requireNonNull(taskId, "taskId");

            return catalog.findTask(taskId).map(this::isTaskCompleted)
                .orElseGet(() -> state.isManuallyCompleted(taskId));
        }

        private List<Requirement> findMissing(Requirement requirement) {
            switch (requirement.getType()) {
                case ALL_OF:
                    return findMissingFromAll(requirement.getConditions());
                case ANY_OF:
                    return findMissingFromClosest(requirement);
                case SKILL:
                    SkillRequirement skill = (SkillRequirement) requirement;
                    return missingUnlessSatisfied(skill, state.getSkillLevel(skill.getSkill()) >= skill.getLevel());
                case COMBAT_LEVEL:
                    CombatLevelRequirement combat = (CombatLevelRequirement) requirement;
                    return missingUnlessSatisfied(combat, combat.currentLevel(state) >= combat.getLevel());
                case COMBINED_SKILL:
                    CombinedSkillRequirement combined = (CombinedSkillRequirement) requirement;
                    return missingUnlessSatisfied(
                        combined,
                        combined.currentLevel(state::getSkillLevel) >= combined.getLevel());
                case ALL_QUESTS:
                    return missingUnlessSatisfied(
                        requirement,
                        ((AllQuestsRequirement) requirement).isSatisfied(state::getVarbit));
                case QUEST:
                    return missingUnlessSatisfied(requirement, isQuestSatisfied((QuestRequirement) requirement));
                case VARBIT:
                    VarbitRequirement varbit = (VarbitRequirement) requirement;
                    int value = state.getVarbit(varbit.getVarbitId());
                    Integer maxValue = varbit.getMaxValue();

                    return missingUnlessSatisfied(
                        varbit,
                        value >= varbit.getMinValue() && (maxValue == null || value <= maxValue));
                case VARP:
                    VarpRequirement varp = (VarpRequirement) requirement;
                    return missingUnlessSatisfied(varp, state.getVarp(varp.getVarpId()) >= varp.getMinValue());
                case ITEM_INVENTORY:
                    ItemQuantityRequirement inventoryItem = (ItemQuantityRequirement) requirement;
                    return missingUnlessSatisfied(
                        inventoryItem,
                        state.hasInventoryQuantity(inventoryItem.getItemId(), inventoryItem.getQuantity()));
                case ITEM_BANK:
                    ItemQuantityRequirement bankItem = (ItemQuantityRequirement) requirement;
                    return missingUnlessSatisfied(
                        bankItem,
                        state.hasBankQuantity(bankItem.getItemId(), bankItem.getQuantity()));
                case ITEM_OWNED:
                    ItemQuantityRequirement ownedItem = (ItemQuantityRequirement) requirement;
                    return missingUnlessSatisfied(
                        ownedItem,
                        state.hasOwnedQuantity(ownedItem.getItemId(), ownedItem.getQuantity()));
                case TASK_COMPLETED:
                    TaskCompletedRequirement task = (TaskCompletedRequirement) requirement;
                    return missingUnlessSatisfied(task, isTaskCompleted(task.getTaskId()));
                case MANUAL:
                    return List.of(requirement);
                default:
                    throw new IllegalArgumentException("Unsupported requirement: " + requirement.getType());
            }
        }

        private List<Requirement> findMissingFromAll(List<Requirement> conditions) {
            List<Requirement> missing = new ArrayList<>();

            for (Requirement condition : conditions) {
                missing.addAll(findMissing(condition));
            }

            return missing;
        }

        private List<Requirement> findMissingFromClosest(Requirement requirement) {
            List<Requirement> closest = null;

            for (Requirement condition : requirement.getConditions()) {
                List<Requirement> missing = findMissing(condition);

                if (missing.isEmpty()) {
                    return missing;
                }
                if (closest == null || missing.size() < closest.size()) {
                    closest = missing;
                }
            }

            return closest == null ? List.of(requirement) : closest;
        }

        private static List<Requirement> missingUnlessSatisfied(Requirement requirement, boolean satisfied) {
            return satisfied ? List.of() : List.of(requirement);
        }

        private boolean isQuestSatisfied(QuestRequirement requirement) {
            QuestState actual = state.getQuestState(requirement.getQuest());
            QuestState required = requirement.getState();

            return actual == required || (required == QuestState.IN_PROGRESS && actual == QuestState.FINISHED);
        }
    }
}
