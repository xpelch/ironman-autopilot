package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import java.util.Objects;
import lombok.Getter;

@Getter
public final class RouteTaskEntry {
    private final TaskDefinition task;
    private final String chapterId;
    private final String chapterTitle;
    private final RouteTaskStatus status;

    RouteTaskEntry(TaskDefinition task, ChapterDefinition chapter, RouteTaskStatus status) {
        this.task = Objects.requireNonNull(task, "task");
        chapterId = chapter.getId();
        chapterTitle = chapter.getTitle();
        this.status = Objects.requireNonNull(status, "status");
    }
}
