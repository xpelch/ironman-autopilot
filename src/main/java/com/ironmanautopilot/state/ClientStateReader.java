package com.ironmanautopilot.state;

import com.ironmanautopilot.model.WorldLocation;
import java.util.Map;
import java.util.Optional;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;

public interface ClientStateReader {
    boolean isLoggedIn();

    boolean isBankOpen();

    int getRealSkillLevel(Skill skill);

    int getSkillExperience(Skill skill);

    QuestState getQuestState(Quest quest);

    int getVarbitValue(int varbitId);

    int getVarpValue(int varpId);

    // An absent container has not been loaded. A present empty map is a loaded container with no items.
    Optional<Map<Integer, Integer>> readItemContainer(int inventoryId);

    Optional<WorldLocation> getPlayerLocation();
}
