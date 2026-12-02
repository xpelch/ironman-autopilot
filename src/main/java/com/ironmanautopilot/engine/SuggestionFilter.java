package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskTag;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.Getter;

@Getter
public final class SuggestionFilter {
    private final Set<TaskTag> requiredTags;
    private final Set<TaskCategory> categories;
    private final Optional<Integer> maxEstimatedMinutes;
    private final boolean includeAlmostReady;
    private final Optional<String> activeRouteId;
    private final int maxResults;

    private SuggestionFilter(Builder builder) {
        requiredTags = Set.copyOf(builder.requiredTags);
        categories = Set.copyOf(builder.categories);
        maxEstimatedMinutes = builder.maxEstimatedMinutes;
        includeAlmostReady = builder.includeAlmostReady;
        activeRouteId = builder.activeRouteId;
        maxResults = builder.maxResults;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static void validateMaxEstimatedMinutes(int maxEstimatedMinutes) {
        if (maxEstimatedMinutes < 0) {
            throw new IllegalArgumentException("Maximum estimated minutes must be non-negative");
        }
    }

    public static final class Builder {
        private Set<TaskTag> requiredTags = Set.of();
        private Set<TaskCategory> categories = Set.of();
        private Optional<Integer> maxEstimatedMinutes = Optional.empty();
        private boolean includeAlmostReady;
        private Optional<String> activeRouteId = Optional.empty();
        private int maxResults = Integer.MAX_VALUE;

        private Builder() {
        }

        public Builder requiredTags(Set<TaskTag> requiredTags) {
            this.requiredTags = Objects.requireNonNull(requiredTags, "requiredTags");
            return this;
        }

        public Builder categories(Set<TaskCategory> categories) {
            this.categories = Objects.requireNonNull(categories, "categories");
            return this;
        }

        public Builder maxEstimatedMinutes(int maxEstimatedMinutes) {
            validateMaxEstimatedMinutes(maxEstimatedMinutes);
            this.maxEstimatedMinutes = Optional.of(maxEstimatedMinutes);
            return this;
        }

        public Builder includeAlmostReady(boolean includeAlmostReady) {
            this.includeAlmostReady = includeAlmostReady;
            return this;
        }

        public Builder activeRouteId(String activeRouteId) {
            this.activeRouteId = Optional.of(activeRouteId);
            return this;
        }

        public Builder maxResults(int maxResults) {
            if (maxResults <= 0) {
                throw new IllegalArgumentException("Maximum results must be positive");
            }

            this.maxResults = maxResults;
            return this;
        }

        public SuggestionFilter build() {
            return new SuggestionFilter(this);
        }
    }
}
