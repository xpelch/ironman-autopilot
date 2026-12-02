package com.ironmanautopilot.engine;

import com.ironmanautopilot.model.ChapterDefinition;
import com.ironmanautopilot.model.ManualRequirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskCategory;
import com.ironmanautopilot.model.TaskDefinition;
import java.util.List;

final class EngineFixtures {
    private EngineFixtures() {
    }

    static TaskDefinition.Builder task(String taskId) {
        return task(taskId, TaskCategory.UNLOCK);
    }

    static TaskDefinition.Builder task(String taskId, TaskCategory category) {
        return TaskDefinition.builder(taskId, "Task " + taskId, category).completion(new ManualRequirement());
    }

    static RouteDefinition route(String routeId, String... taskIds) {
        return RouteDefinition.builder(routeId, "Test route", "Test data")
            .chapters(List.of(new ChapterDefinition("start", "Start", List.of(taskIds))))
            .build();
    }
}
