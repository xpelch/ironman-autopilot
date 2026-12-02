package com.ironmanautopilot.model;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;

@Getter
public final class RouteDefinition {
    @Getter(AccessLevel.NONE)
    private final String routeId;
    private final String name;
    private final String source;
    private final List<ChapterDefinition> chapters;
    private final List<String> orderedTaskIds;

    private RouteDefinition(Builder builder) {
        routeId = builder.routeId;
        name = builder.name;
        source = builder.source;
        chapters = List.copyOf(builder.chapters);
        orderedTaskIds = chapters.stream()
            .flatMap(chapter -> chapter.getTaskIds().stream())
            .collect(Collectors.toUnmodifiableList());
    }

    public String getId() {
        return routeId;
    }

    public static Builder builder(String routeId, String name, String source) {
        return new Builder(routeId, name, source);
    }

    public static final class Builder {
        private final String routeId;
        private final String name;
        private final String source;
        private List<ChapterDefinition> chapters = List.of();

        private Builder(String routeId, String name, String source) {
            this.routeId = Objects.requireNonNull(routeId, "routeId");
            this.name = Objects.requireNonNull(name, "name");
            this.source = Objects.requireNonNull(source, "source");
        }

        public Builder chapters(List<ChapterDefinition> chapters) {
            this.chapters = Objects.requireNonNull(chapters, "chapters");
            return this;
        }

        public RouteDefinition build() {
            return new RouteDefinition(this);
        }
    }
}
