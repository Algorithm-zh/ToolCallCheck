package dev.toolcallcheck;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class UpstreamExamplesIT {
    record Evidence(String springAi, String javaVersion, List<String> sources, List<ExplorationReport> results) {}

    @Test
    void compareFlatAndNestedChecksOnUnmodifiedSources(@TempDir Path classes) throws Exception {
        PinnedSources.compile(classes, "MathTools.java", "CalendarStubTools.java", "TodoWriteTool.java");
        var results = new ArrayList<ExplorationReport>();
        try (var loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, getClass().getClassLoader())) {
            for (String type : List.of("org.springframework.ai.mcp.sample.server.MathTools",
                    "com.alibaba.cloud.ai.examples.multiagents.supervisor.tools.CalendarStubTools",
                    "org.springaicommunity.agent.tools.TodoWriteTool")) {
                var owner = loader.loadClass(type);
                var flat = ToolCallCheck.scan(owner);
                flat.verify();
                for (var method : flat.tools()) {
                    var check = ToolCallCheck.inspect(owner, method.method());
                    var report = check.explore();
                    assertFalse(report.truncated());
                    results.add(report);
                    System.out.printf("%s %s trials=%d failures=%d collisions=%d%n", owner.getSimpleName(),
                            method.method(), report.trials().size(), report.bindingFailures().size(), report.collisions().size());
                    for (var trial : report.bindingFailures()) {
                        for (var request : trial.requests()) {
                            assertEquals(request.status(), check.probe(request.input()).status());
                        }
                    }
                }
            }
        }
        var evidence = new Evidence(System.getProperty("tested.version"), System.getProperty("java.version"),
                Files.readAllLines(Path.of("src/test/resources/upstream.txt")).stream()
                        .filter(line -> !line.endsWith("/TravelTools.java") && !line.contains("/langchain4j/langchain4j/"))
                        .toList(), results);
        var json = new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(evidence);
        Files.writeString(Path.of("target/upstream-exploration.json"), json);
        assertEquals(6, results.size());
        assertTrue(results.stream().flatMap(r -> r.trials().stream())
                .anyMatch(t -> t.paths().contains("/todos/0/content")));
        assertTrue(results.stream().flatMap(r -> r.collisions().stream())
                .anyMatch(t -> t.requests().get(1).input().contains("9007199254740993")));
        assertTrue(results.stream().flatMap(r -> r.bindingFailures().stream())
                .anyMatch(t -> t.paths().contains("/durationMinutes")));
    }
}
