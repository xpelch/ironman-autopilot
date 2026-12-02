package com.ironmanautopilot.model;

import java.util.Objects;
import lombok.Getter;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;

@Getter
public final class QuestRequirement implements Requirement {
    private final Quest quest;
    private final QuestState state;

    public QuestRequirement(Quest quest, QuestState state) {
        this.quest = Objects.requireNonNull(quest, "quest");
        this.state = Objects.requireNonNull(state, "state");
    }

    @Override
    public RequirementType getType() {
        return RequirementType.QUEST;
    }
}
