package com.ironmanautopilot.ui.model;

import lombok.NonNull;
import lombok.Value;

@Value
public class UpNextViewModel {
    @NonNull String taskId;
    @NonNull String title;
    int estimatedMinutes;
}
