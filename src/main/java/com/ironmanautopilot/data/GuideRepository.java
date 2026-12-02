package com.ironmanautopilot.data;

import com.google.gson.Gson;
import com.ironmanautopilot.model.RouteDefinition;
import com.ironmanautopilot.model.TaskDefinition;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class GuideRepository {
    private static final String DATA_DIRECTORY = "data/";
    private static final String MANIFEST = DATA_DIRECTORY + "manifest.json";

    private GuideRepository() {
    }

    public static GuideCatalog of(List<TaskDefinition> tasks, List<RouteDefinition> routes) {
        List<TaskDefinition> taskSnapshot = List.copyOf(tasks);
        List<RouteDefinition> routeSnapshot = List.copyOf(routes);
        GuideValidationResult validation = GuideValidator.validate(taskSnapshot, routeSnapshot);

        if (!validation.isValid()) {
            throw new GuideDataException("Invalid guide data:\n" + String.join("\n", validation.getErrors()));
        }

        return new GuideCatalog(taskSnapshot, routeSnapshot);
    }

    public static GuideCatalog loadFromClasspath(Gson baseGson) {
        return loadFromClasspath(baseGson, GuideRepository.class.getClassLoader());
    }

    static GuideCatalog loadFromClasspath(Gson baseGson, ClassLoader resources) {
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

    private static <Value> Value readResource(ClassLoader resources, String path, Function<Reader, Value> read) {
        InputStream stream = resources.getResourceAsStream(path);

        if (stream == null) {
            throw new GuideDataException("Missing guide resource '" + path + "'");
        }

        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return read.apply(reader);
        } catch (IOException | GuideDataException exception) {
            throw new GuideDataException(
                "Could not load guide resource '" + path + "': " + exception.getMessage(),
                exception);
        }
    }
}
