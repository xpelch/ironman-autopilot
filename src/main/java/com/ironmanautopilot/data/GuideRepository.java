package com.ironmanautopilot.data;

import com.google.gson.Gson;
import com.ironmanautopilot.model.Requirement;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import com.ironmanautopilot.model.VarbitRequirement;
import com.ironmanautopilot.model.VarpRequirement;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;

public final class GuideRepository {
    private static final String DATA_DIRECTORY = "data/";
    private static final String MANIFEST = DATA_DIRECTORY + "manifest.json";

    private final Map<String, TaskDefinition> tasksById;
    private final Map<String, RouteDefinition> routesById;
    @Getter
    private final List<TaskDefinition> allTasks;
    @Getter
    private final List<RouteDefinition> allRoutes;
    @Getter
    private final Set<Integer> referencedVarbitIds;
    @Getter
    private final Set<Integer> referencedVarpIds;
    private final Map<String, Integer> downstreamUnlockCounts;

    private GuideRepository(List<TaskDefinition> tasks, List<RouteDefinition> routes) {
        allTasks = List.copyOf(tasks);
        allRoutes = List.copyOf(routes);

        GuideValidationResult validation = GuideValidator.validate(allTasks, allRoutes);
        if (!validation.isValid()) {
            throw new GuideDataException("Invalid guide data:\n" + String.join("\n", validation.getErrors()));
        }

        tasksById = allTasks.stream()
            .collect(Collectors.toUnmodifiableMap(TaskDefinition::getId, Function.identity()));
        routesById = allRoutes.stream()
            .collect(Collectors.toUnmodifiableMap(RouteDefinition::getId, Function.identity()));
        referencedVarbitIds = allRequirements()
            .filter(VarbitRequirement.class::isInstance)
            .map(VarbitRequirement.class::cast)
            .map(VarbitRequirement::getVarbitId)
            .collect(Collectors.toUnmodifiableSet());
        referencedVarpIds = allRequirements()
            .filter(VarpRequirement.class::isInstance)
            .map(VarpRequirement.class::cast)
            .map(VarpRequirement::getVarpId)
            .collect(Collectors.toUnmodifiableSet());
        downstreamUnlockCounts = countDownstreamUnlocks();
    }

    public static GuideRepository of(List<TaskDefinition> tasks, List<RouteDefinition> routes) {
        return new GuideRepository(tasks, routes);
    }

    public static GuideRepository loadFromClasspath(Gson baseGson) {
        return loadFromClasspath(baseGson, GuideRepository.class.getClassLoader());
    }

    static GuideRepository loadFromClasspath(Gson baseGson, ClassLoader resources) {
        GuideJsonCodec codec = new GuideJsonCodec(baseGson);
        GuideJsonCodec.Manifest manifest = readResource(resources, MANIFEST, codec::readManifest);
        List<TaskDefinition> tasks = new ArrayList<>();
        List<RouteDefinition> routes = new ArrayList<>();

        for (String taskFile : manifest.getTaskFiles()) {
            tasks.addAll(readResource(resources, DATA_DIRECTORY + taskFile, codec::readTasks));
        }
        for (String routeFile : manifest.getRouteFiles()) {
            routes.add(readResource(resources, DATA_DIRECTORY + routeFile, codec::readRoute));
        }

        return of(tasks, routes);
    }

    public Optional<TaskDefinition> findTask(String taskId) {
        return Optional.ofNullable(tasksById.get(taskId));
    }

    public TaskDefinition getTask(String taskId) {
        return findTask(taskId).orElseThrow(() -> new NoSuchElementException("Unknown task ID '" + taskId + "'"));
    }

    public Optional<RouteDefinition> findRoute(String routeId) {
        return Optional.ofNullable(routesById.get(routeId));
    }

    /** Counts distinct direct and transitive dependents linked through task prerequisites. */
    public Map<String, Integer> getDownstreamUnlockCounts() {
        return downstreamUnlockCounts;
    }

    private Stream<Requirement> allRequirements() {
        return allTasks.stream()
            .flatMap(task -> Stream.of(task.getPrerequisites(), task.getCompletion()))
            .flatMap(root -> GuideRequirements.flatten(root).stream());
    }

    private Map<String, Integer> countDownstreamUnlocks() {
        Map<String, Set<String>> prerequisitesByTask = new LinkedHashMap<>();
        allTasks.forEach(task -> prerequisitesByTask.put(
            task.getId(), GuideRequirements.taskDependencies(task.getPrerequisites())));

        Map<String, Set<String>> dependentsByTask = GuideRequirements.dependentsByTask(prerequisitesByTask);
        return allTasks.stream().collect(Collectors.toUnmodifiableMap(TaskDefinition::getId,
            task -> countReachableTasks(dependentsByTask.get(task.getId()), dependentsByTask)));
    }

    private static int countReachableTasks(Set<String> directDependents, Map<String, Set<String>> dependentsByTask) {
        Set<String> reached = new HashSet<>(directDependents);
        Deque<String> pending = new ArrayDeque<>(directDependents);

        while (!pending.isEmpty()) {
            String taskId = pending.removeFirst();
            for (String dependent : dependentsByTask.get(taskId)) {
                if (reached.add(dependent)) {
                    pending.add(dependent);
                }
            }
        }

        return reached.size();
    }

    private static <Value> Value readResource(ClassLoader resources, String path, Function<Reader, Value> read) {
        InputStream stream = resources.getResourceAsStream(path);
        if (stream == null) {
            throw new GuideDataException("Missing guide resource '" + path + "'");
        }

        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return read.apply(reader);
        } catch (IOException | GuideDataException exception) {
            throw new GuideDataException("Could not load guide resource '" + path + "': " + exception.getMessage(), exception);
        }
    }
}
