package com.ironmanautopilot.ui;

public interface AutopilotPanelActions {
    void openWiki(String wikiUrl);

    void selectRoute(String routeId);

    void advanceStep(String taskId, int expectedStepIndex);

    void rewindSteps(String taskId);

    void completeTask(String taskId);

    void unmarkTaskCompleted(String taskId);

    void skipTask(String taskId);

    void unskipTask(String taskId);

    void resetSkippedTasks();

    void focusTask(String taskId);

    void clearFocusedTask();

    void setGuidancePaused(boolean paused);

    void setIncludeAlmostReady(boolean includeAlmostReady);
}
