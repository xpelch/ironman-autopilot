package com.ironmanautopilot.ui.model;

import java.util.Optional;
import lombok.NonNull;
import lombok.Value;
import net.runelite.api.Skill;

@Value
public class PrerequisiteRow {
    @NonNull String text;
    boolean satisfied;
    @NonNull Optional<Skill> skillIcon;
}
