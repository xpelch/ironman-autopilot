package com.ironmanautopilot.ui.model;

import static com.ironmanautopilot.TestFixtures.task;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.ironmanautopilot.data.GuideCatalog;
import com.ironmanautopilot.model.AllOfRequirement;
import com.ironmanautopilot.model.AllQuestsRequirement;
import com.ironmanautopilot.model.AnyOfRequirement;
import com.ironmanautopilot.model.CombatLevelRequirement;
import com.ironmanautopilot.model.CombinedSkillRequirement;
import com.ironmanautopilot.model.ItemQuantityRequirement;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.QuestRequirement;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RequirementType;
import com.ironmanautopilot.model.SkillRequirement;
import com.ironmanautopilot.model.TaskCompletedRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.state.AccountState;
import com.ironmanautopilot.ui.model.RequirementFormatter.FormattedRequirement;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

final class RequirementFormatterTest {
    private static final GuideCatalog CATALOG = GuideCatalog.of(List.of(task("waterfall").build()), List.of());

    @ParameterizedTest
    @CsvSource({"3,Thieving 5 (now 3)", "5,Thieving 5", "7,Thieving 5"})
    void format_skillRequirement_includesIconAndLevelIfMissing(int currentLevel, String expectedText) {
        Requirement requirement = new SkillRequirement(Skill.THIEVING, 5);
        AccountState state = AccountState.builder().skillLevels(Map.of(Skill.THIEVING, currentLevel)).build();

        FormattedRequirement formatted = RequirementFormatter.format(requirement, CATALOG, state);

        assertEquals(new FormattedRequirement(expectedText, Optional.of(Skill.THIEVING)), formatted);
    }

    @ParameterizedTest
    @MethodSource("textRequirements")
    void format_textRequirement_returnsExpectedTextWithoutIcon(Requirement requirement, String expectedText) {
        AccountState state = AccountState.builder().build();

        FormattedRequirement formatted = RequirementFormatter.format(requirement, CATALOG, state);

        assertEquals(new FormattedRequirement(expectedText, Optional.empty()), formatted);
    }

    private static Stream<Arguments> textRequirements() {
        Requirement quest = new QuestRequirement(Quest.WATERFALL_QUEST, QuestState.FINISHED);
        Requirement skill = new SkillRequirement(Skill.THIEVING, 5);

        return Stream.of(
            Arguments.of(quest, "Waterfall Quest"),
            Arguments.of(new AllQuestsRequirement(), "Complete all current quests"),
            Arguments.of(
                new QuestRequirement(Quest.FAIRYTALE_I__GROWING_PAINS, QuestState.IN_PROGRESS),
                "Fairytale I - Growing Pains (In progress)"),
            Arguments.of(
                new QuestRequirement(Quest.WATERFALL_QUEST, QuestState.NOT_STARTED),
                "Waterfall Quest (Not started)"),
            Arguments.of(
                new VarbitRequirement(VarbitID.STAMINA_ACTIVE, 1),
                "Varbit " + VarbitID.STAMINA_ACTIVE + " >= 1"),
            Arguments.of(
                new VarbitRequirement(VarbitID.VARROCK_HARD_REWARD, 0, 0),
                "Varbit " + VarbitID.VARROCK_HARD_REWARD + " <= 0"),
            Arguments.of(
                new VarbitRequirement(VarbitID.MISC_APPROVAL, 127, 127),
                "Varbit " + VarbitID.MISC_APPROVAL + " in [127..127]"),
            Arguments.of(
                new VarpRequirement(VarPlayerID.MCANNON, 3),
                "Varp " + VarPlayerID.MCANNON + " >= 3"),
            itemCase(RequirementType.ITEM_INVENTORY, " (inv)"),
            itemCase(RequirementType.ITEM_BANK, " (bank)"),
            itemCase(RequirementType.ITEM_OWNED, ""),
            Arguments.of(new TaskCompletedRequirement("waterfall"), "Task waterfall"),
            Arguments.of(new TaskCompletedRequirement("unknown"), "unknown"),
            Arguments.of(new ManualRequirement(), "Manual completion"),
            Arguments.of(new AllOfRequirement(List.of()), "No requirements"),
            Arguments.of(new AnyOfRequirement(List.of()), "No alternatives"),
            Arguments.of(new AllOfRequirement(List.of(quest, skill)), "(Waterfall Quest and Thieving 5 (now 1))"),
            Arguments.of(new AnyOfRequirement(List.of(quest, skill)), "(Waterfall Quest or Thieving 5 (now 1))"));
    }

    @ParameterizedTest
    @MethodSource("combatAndCombinedLevels")
    void format_combinedLevels_showsCurrentLevelOnlyWhenMissing(
        Requirement requirement, AccountState state, String expectedText) {
        assertEquals(new FormattedRequirement(expectedText, Optional.empty()),
            RequirementFormatter.format(requirement, CATALOG, state));
    }

    private static Stream<Arguments> combatAndCombinedLevels() {
        Requirement combat = new CombatLevelRequirement(85);
        Requirement combined = new CombinedSkillRequirement(List.of(Skill.ATTACK, Skill.STRENGTH), 130);
        AccountState previousLevels = AccountState.builder().skillLevels(Map.of(
            Skill.ATTACK, 60, Skill.STRENGTH, 55, Skill.DEFENCE, 60, Skill.HITPOINTS, 60, Skill.PRAYER, 42)).build();
        AccountState higherLevels = AccountState.builder().skillLevels(Map.of(
            Skill.ATTACK, 75, Skill.STRENGTH, 70, Skill.DEFENCE, 70, Skill.HITPOINTS, 70, Skill.PRAYER, 43)).build();

        return Stream.of(
            Arguments.of(combat, previousLevels, "Combat 85 (now 72)"),
            Arguments.of(combat, higherLevels, "Combat 85"),
            Arguments.of(combined, previousLevels, "Attack + Strength 130 (now 115)"),
            Arguments.of(combined, higherLevels, "Attack + Strength 130"));
    }

    private static Arguments itemCase(RequirementType type, String suffix) {
        return Arguments.of(
            new ItemQuantityRequirement(type, ItemID.COINS, 500),
            "Item #" + ItemID.COINS + " x500" + suffix);
    }
}
