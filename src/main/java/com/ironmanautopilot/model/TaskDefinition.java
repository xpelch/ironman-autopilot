package com.ironmanautopilot.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;

@Getter
public final class TaskDefinition {
    @Getter(AccessLevel.NONE)
    private final String taskId;
    private final String title;
    private final Optional<String> summary;
    private final Optional<String> wikiUrl;
    private final TaskCategory category;
    private final Set<TaskTag> tags;
    private final int estimatedMinutes;
    private final int impactWeight;
    private final boolean repeatable;
    private final Requirement prerequisites;
    private final Requirement completion;
    private final List<ItemRequirement> recommendedItems;
    private final List<StepDefinition> steps;

    private TaskDefinition(Builder builder) {
        taskId = builder.taskId;
        title = builder.title;
        summary = builder.summary;
        wikiUrl = builder.wikiUrl;
        category = builder.category;
        tags = Set.copyOf(builder.tags);
        estimatedMinutes = builder.estimatedMinutes;
        impactWeight = builder.impactWeight;
        repeatable = builder.repeatable;
        prerequisites = builder.prerequisites;
        completion = Objects.requireNonNull(builder.completion, "completion");
        recommendedItems = List.copyOf(builder.recommendedItems);
        steps = List.copyOf(builder.steps);
    }

    public String getId() {
        return taskId;
    }

    public static Builder builder(String taskId, String title, TaskCategory category) {
        return new Builder(taskId, title, category);
    }

    public static final class Builder {
        private final String taskId;
        private final String title;
        private final TaskCategory category;
        private Optional<String> summary = Optional.empty();
        private Optional<String> wikiUrl = Optional.empty();
        private Set<TaskTag> tags = Set.of();
        private int estimatedMinutes;
        private int impactWeight;
        private boolean repeatable;
        private Requirement prerequisites = new AllOfRequirement(List.of());
        private Requirement completion;
        private List<ItemRequirement> recommendedItems = List.of();
        private List<StepDefinition> steps = List.of();

        private Builder(String taskId, String title, TaskCategory category) {
            this.taskId = Objects.requireNonNull(taskId, "taskId");
            this.title = Objects.requireNonNull(title, "title");
            this.category = Objects.requireNonNull(category, "category");
        }

        public Builder summary(String summary) {
            this.summary = Optional.of(summary);
            return this;
        }

        public Builder wikiUrl(String wikiUrl) {
            this.wikiUrl = Optional.of(wikiUrl);
            return this;
        }

        public Builder tags(Set<TaskTag> tags) {
            this.tags = Objects.requireNonNull(tags, "tags");
            return this;
        }

        public Builder estimatedMinutes(int estimatedMinutes) {
            this.estimatedMinutes = estimatedMinutes;
            return this;
        }

        public Builder impactWeight(int impactWeight) {
            this.impactWeight = impactWeight;
            return this;
        }

        public Builder repeatable(boolean repeatable) {
            this.repeatable = repeatable;
            return this;
        }

        public Builder prerequisites(Requirement prerequisites) {
            this.prerequisites = Objects.requireNonNull(prerequisites, "prerequisites");
            return this;
        }

        public Builder completion(Requirement completion) {
            this.completion = Objects.requireNonNull(completion, "completion");
            return this;
        }

        public Builder recommendedItems(List<ItemRequirement> recommendedItems) {
            this.recommendedItems = Objects.requireNonNull(recommendedItems, "recommendedItems");
            return this;
        }

        public Builder steps(List<StepDefinition> steps) {
            this.steps = Objects.requireNonNull(steps, "steps");
            return this;
        }

        public TaskDefinition build() {
            return new TaskDefinition(this);
        }
    }
}
