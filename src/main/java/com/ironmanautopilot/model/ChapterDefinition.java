package com.ironmanautopilot.model;

import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;

@Getter
public final class ChapterDefinition {
    @Getter(AccessLevel.NONE)
    private final String chapterId;
    private final String title;
    private final List<String> taskIds;

    public ChapterDefinition(String chapterId, String title, List<String> taskIds) {
        this.chapterId = Objects.requireNonNull(chapterId, "chapterId");
        this.title = Objects.requireNonNull(title, "title");
        this.taskIds = List.copyOf(taskIds);
    }

    public String getId() {
        return chapterId;
    }
}
