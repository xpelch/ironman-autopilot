package com.ironmanautopilot.ui.model;

import com.ironmanautopilot.engine.RouteTaskStatus;
import com.ironmanautopilot.model.ChapterDefinition;
import java.util.List;
import lombok.Value;

@Value
public class ChapterViewModel {
    String chapterId;
    String title;
    int completedCount;
    int totalCount;
    boolean containsActiveTask;
    List<RouteTaskRowViewModel> tasks;

    ChapterViewModel(ChapterDefinition chapter, List<RouteTaskRowViewModel> tasks) {
        chapterId = chapter.getId();
        title = chapter.getTitle();
        this.tasks = List.copyOf(tasks);
        totalCount = tasks.size();
        completedCount = (int) tasks.stream().filter(row -> row.getStatus() == RouteTaskStatus.COMPLETED).count();
        containsActiveTask = tasks.stream().anyMatch(RouteTaskRowViewModel::isActive);
    }
}
