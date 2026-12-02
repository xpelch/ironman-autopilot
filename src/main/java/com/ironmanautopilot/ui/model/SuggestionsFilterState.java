package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.engine.SuggestionFilter;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskTag;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.Value;

@Value
public class SuggestionsFilterState {
    Set<TaskTag> selectedTags;
    Optional<TaskCategory> category;
    Optional<Integer> maxEstimatedMinutes;
    boolean includeAlmostReady;

    private SuggestionsFilterState(Builder builder) {
        selectedTags = Set.copyOf(builder.selectedTags);
        category = builder.category;
        maxEstimatedMinutes = builder.maxEstimatedMinutes;
        includeAlmostReady = builder.includeAlmostReady;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        Builder builder = new Builder();
        builder.selectedTags = selectedTags;
        builder.category = category;
        builder.maxEstimatedMinutes = maxEstimatedMinutes;
        builder.includeAlmostReady = includeAlmostReady;
        return builder;
    }

    public SuggestionsFilterState withSelectedTags(Set<TaskTag> tags) {
        return toBuilder().selectedTags(tags).build();
    }

    public SuggestionsFilterState withCategory(Optional<TaskCategory> selectedCategory) {
        return toBuilder().category(selectedCategory).build();
    }

    public SuggestionsFilterState withMaxEstimatedMinutes(Optional<Integer> minutes) {
        return toBuilder().maxEstimatedMinutes(minutes).build();
    }

    public SuggestionsFilterState withIncludeAlmostReady(boolean include) {
        return toBuilder().includeAlmostReady(include).build();
    }

    public int getActiveDrawerFilterCount() {
        return (category.isPresent() ? 1 : 0) + (maxEstimatedMinutes.isPresent() ? 1 : 0);
    }

    public boolean hasAnyActiveFilter() {
        return !selectedTags.isEmpty() || getActiveDrawerFilterCount() > 0;
    }

    public SuggestionFilter toEngineFilter(Optional<String> activeRouteId) {
        SuggestionFilter.Builder builder = SuggestionFilter.builder()
            .requiredTags(selectedTags)
            .categories(category.map(Set::of).orElseGet(Set::of))
            .includeAlmostReady(includeAlmostReady);
        maxEstimatedMinutes.ifPresent(builder::maxEstimatedMinutes);
        activeRouteId.ifPresent(builder::activeRouteId);
        return builder.build();
    }

    public static final class Builder {
        private Set<TaskTag> selectedTags = Set.of();
        private Optional<TaskCategory> category = Optional.empty();
        private Optional<Integer> maxEstimatedMinutes = Optional.empty();
        private boolean includeAlmostReady = true;

        private Builder() {
        }

        public Builder selectedTags(Set<TaskTag> tags) {
            selectedTags = Objects.requireNonNull(tags, "tags");
            return this;
        }

        public Builder category(TaskCategory selectedCategory) {
            return category(Optional.of(selectedCategory));
        }

        public Builder category(Optional<TaskCategory> selectedCategory) {
            category = Objects.requireNonNull(selectedCategory, "selectedCategory");
            return this;
        }

        public Builder maxEstimatedMinutes(int minutes) {
            return maxEstimatedMinutes(Optional.of(minutes));
        }

        public Builder maxEstimatedMinutes(Optional<Integer> minutes) {
            Objects.requireNonNull(minutes, "minutes");

            if (minutes.filter(value -> value < 0).isPresent()) {
                throw new IllegalArgumentException("Maximum estimated minutes must be non-negative");
            }

            maxEstimatedMinutes = minutes;
            return this;
        }

        public Builder includeAlmostReady(boolean include) {
            includeAlmostReady = include;
            return this;
        }

        public SuggestionsFilterState build() {
            return new SuggestionsFilterState(this);
        }
    }
}
