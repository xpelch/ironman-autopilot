package com.ironmanautopilot.ui.model;

import lombok.NonNull;
import lombok.Value;

@Value
public class UndoAction {
    @NonNull UndoActionType type;
    @NonNull String taskId;
    @NonNull String taskTitle;

    public String getBannerText() {
        switch (type) {
            case SKIPPED:
                return "Skipped " + taskTitle;
            case COMPLETED:
                return "Completed " + taskTitle;
            default:
                throw new IllegalArgumentException("Unsupported undo action: " + type);
        }
    }
}
