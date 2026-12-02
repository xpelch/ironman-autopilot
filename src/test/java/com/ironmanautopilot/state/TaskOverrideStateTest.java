package com.ironmanautopilot.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

public final class TaskOverrideStateTest {
    private static final String TASK = "waterfall";
    private static final String OTHER_TASK = "cloak";
    private static final TaskOverrideState EXISTING =
        new TaskOverrideState(Set.of(OTHER_TASK), Set.of(OTHER_TASK));

    @ParameterizedTest
    @MethodSource("transitions")
    void update_taskOverride_returnsExpectedState(
        TaskOverrideState initial, UnaryOperator<TaskOverrideState> update, TaskOverrideState expected) {
        TaskOverrideState result = update.apply(initial);

        assertEquals(expected, result);
    }

    @ParameterizedTest
    @MethodSource("transitions")
    void update_alreadyApplied_returnsSameState(
        TaskOverrideState initial, UnaryOperator<TaskOverrideState> update, TaskOverrideState updated) {
        TaskOverrideState result = update.apply(updated);

        assertSame(updated, result);
    }

    private static Stream<Arguments> transitions() {
        Set<String> bothTasks = Set.of(OTHER_TASK, TASK);
        TaskOverrideState completed = new TaskOverrideState(bothTasks, Set.of(OTHER_TASK));
        TaskOverrideState skipped = new TaskOverrideState(Set.of(OTHER_TASK), bothTasks);
        return Stream.of(
            transition(EXISTING, state -> state.markCompleted(TASK), completed),
            transition(completed, state -> state.unmarkCompleted(TASK), EXISTING),
            transition(EXISTING, state -> state.skip(TASK), skipped),
            transition(skipped, state -> state.unskip(TASK), EXISTING),
            transition(skipped, TaskOverrideState::resetSkipped, new TaskOverrideState(Set.of(OTHER_TASK), Set.of())));
    }

    private static Arguments transition(
        TaskOverrideState initial, UnaryOperator<TaskOverrideState> update, TaskOverrideState expected) {
        return Arguments.of(initial, update, expected);
    }
}
