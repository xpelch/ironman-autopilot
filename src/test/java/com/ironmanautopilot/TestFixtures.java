package com.ironmanautopilot;

import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskDefinition;
import java.util.List;

public final class TestFixtures {
    private TestFixtures() {
    }

    public static TaskDefinition.Builder task(String taskId) {
        return task(taskId, TaskCategory.UNLOCK);
    }

    public static TaskDefinition.Builder task(String taskId, TaskCategory category) {
        return TaskDefinition.builder(taskId, "Task " + taskId, category).completion(new ManualRequirement());
    }

    public static RouteDefinition route(String routeId, String... taskIds) {
        return RouteDefinition.builder(routeId, "Test route", "Test data")
            .chapters(List.of(new ChapterDefinition("start", "Start", List.of(taskIds))))
            .build();
    }
}
