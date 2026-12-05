package com.ironmanautopilot.model;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.Getter;
import net.runelite.api.Quest;
import net.runelite.api.Skill;

@Getter
public final class StepDefinition {
    private final Set<TeleportSpell> teleportSpells;
    private final Set<Integer> teleportItemIds;
    private final StepType type;
    private final String description;
    private final Optional<WorldLocation> worldPoint;
    private final int radius;
    private final Set<Integer> npcIds;
    private final List<String> dialogHints;
    private final Set<Integer> objectIds;
    private final Optional<String> action;
    private final List<ItemRequirement> items;
    private final Optional<Quest> quest;
    private final Optional<Skill> skill;
    private final int targetLevel;
    private final Optional<String> locationHint;
    private final List<String> tips;
    private final Optional<Requirement> completion;

    private StepDefinition(Builder builder) {
        teleportSpells = Collections.unmodifiableSet(new LinkedHashSet<>(List.copyOf(builder.teleportSpells)));
        teleportItemIds = Collections.unmodifiableSet(new LinkedHashSet<>(List.copyOf(builder.teleportItemIds)));
        type = builder.type;
        description = builder.description;
        worldPoint = builder.worldPoint;
        radius = builder.radius;
        npcIds = Collections.unmodifiableSet(new LinkedHashSet<>(List.copyOf(builder.npcIds)));
        dialogHints = List.copyOf(builder.dialogHints);
        objectIds = Collections.unmodifiableSet(new LinkedHashSet<>(List.copyOf(builder.objectIds)));
        action = builder.action;
        items = List.copyOf(builder.items);
        quest = builder.quest;
        skill = builder.skill;
        targetLevel = builder.targetLevel;
        locationHint = builder.locationHint;
        tips = List.copyOf(builder.tips);
        completion = builder.completion;
    }

    public static Builder builder(StepType type, String description) {
        return new Builder(type, description);
    }

    public static final class Builder {
        private Set<TeleportSpell> teleportSpells = Set.of();
        private Set<Integer> teleportItemIds = Set.of();

        public Builder teleportSpells(Set<TeleportSpell> teleportSpells) {
            this.teleportSpells = Objects.requireNonNull(teleportSpells, "teleportSpells");
            return this;
        }

        public Builder teleportItemIds(Set<Integer> teleportItemIds) {
            this.teleportItemIds = Objects.requireNonNull(teleportItemIds, "teleportItemIds");
            return this;
        }
        private final StepType type;
        private final String description;
        private Optional<WorldLocation> worldPoint = Optional.empty();
        private int radius;
        private List<Integer> npcIds = List.of();
        private List<String> dialogHints = List.of();
        private List<Integer> objectIds = List.of();
        private Optional<String> action = Optional.empty();
        private List<ItemRequirement> items = List.of();
        private Optional<Quest> quest = Optional.empty();
        private Optional<Skill> skill = Optional.empty();
        private int targetLevel;
        private Optional<String> locationHint = Optional.empty();
        private List<String> tips = List.of();
        private Optional<Requirement> completion = Optional.empty();

        private Builder(StepType type, String description) {
            this.type = Objects.requireNonNull(type, "type");
            this.description = Objects.requireNonNull(description, "description");
        }

        public Builder worldPoint(WorldLocation worldPoint) {
            this.worldPoint = Optional.of(worldPoint);
            return this;
        }

        public Builder radius(int radius) {
            this.radius = radius;
            return this;
        }

        public Builder npcIds(List<Integer> npcIds) {
            this.npcIds = Objects.requireNonNull(npcIds, "npcIds");
            return this;
        }

        public Builder dialogHints(List<String> dialogHints) {
            this.dialogHints = Objects.requireNonNull(dialogHints, "dialogHints");
            return this;
        }

        public Builder objectIds(List<Integer> objectIds) {
            this.objectIds = Objects.requireNonNull(objectIds, "objectIds");
            return this;
        }

        public Builder action(String action) {
            this.action = Optional.of(action);
            return this;
        }

        public Builder items(List<ItemRequirement> items) {
            this.items = Objects.requireNonNull(items, "items");
            return this;
        }

        public Builder quest(Quest quest) {
            this.quest = Optional.of(quest);
            return this;
        }

        public Builder skill(Skill skill) {
            this.skill = Optional.of(skill);
            return this;
        }

        public Builder targetLevel(int targetLevel) {
            this.targetLevel = targetLevel;
            return this;
        }

        public Builder locationHint(String locationHint) {
            this.locationHint = Optional.of(locationHint);
            return this;
        }

        public Builder tips(List<String> tips) {
            this.tips = Objects.requireNonNull(tips, "tips");
            return this;
        }

        public Builder completion(Requirement completion) {
            this.completion = Optional.of(completion);
            return this;
        }

        public StepDefinition build() {
            return new StepDefinition(this);
        }
    }
}
