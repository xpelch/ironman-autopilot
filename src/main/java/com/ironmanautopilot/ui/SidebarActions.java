package com.ironmanautopilot.ui;

import com.ironmanautopilot.ui.model.UndoAction;
import com.ironmanautopilot.ui.model.UndoActionType;
import java.util.Optional;
import java.util.function.Consumer;

final class SidebarActions {
    private final AutopilotPanelActions actions;
    private final Consumer<Optional<UndoAction>> setUndo;
    private final Runnable showAutopilot;

    SidebarActions(
        AutopilotPanelActions actions,
        Consumer<Optional<UndoAction>> setUndo,
        Runnable showAutopilot) {
        this.actions = actions;
        this.setUndo = setUndo;
        this.showAutopilot = showAutopilot;
    }

    void run(Consumer<AutopilotPanelActions> action) {
        clearUndo();
        action.accept(actions);
    }

    void openWiki(String wikiUrl) {
        actions.openWiki(wikiUrl);
    }

    void setGuidancePaused(boolean paused) {
        actions.setGuidancePaused(paused);
    }

    void complete(String taskId, String title) {
        actions.completeTask(taskId);
        setUndo.accept(Optional.of(new UndoAction(UndoActionType.COMPLETED, taskId, title)));
    }

    void skip(String taskId, String title) {
        actions.skipTask(taskId);
        setUndo.accept(Optional.of(new UndoAction(UndoActionType.SKIPPED, taskId, title)));
    }

    void focus(String taskId) {
        run(actions -> actions.focusTask(taskId));
        showAutopilot.run();
    }

    void undo(UndoAction undo) {
        switch (undo.getType()) {
            case SKIPPED:
                run(actions -> actions.unskipTask(undo.getTaskId()));
                break;
            case COMPLETED:
                run(actions -> actions.unmarkTaskCompleted(undo.getTaskId()));
                break;
            default:
                throw new IllegalArgumentException("Unsupported undo action: " + undo.getType());
        }
    }

    void clearUndo() {
        setUndo.accept(Optional.empty());
    }
}
