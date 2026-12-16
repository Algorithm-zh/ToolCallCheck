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

import static dev.toolcallcheck.ToolCallCheck.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class LangChainExamplesIT {
    record Evidence(String langchain4j, List<String> sources, List<ExplorationReport> results) {}

    @Test
    void replayRefundBoundariesOnUnmodifiedExamples(@TempDir Path classes) throws Exception {
        PinnedSources.compile(classes, "Booking.java", "BookingRepository.java", "BookingNotFoundException.java",
                "BookingTools.java", "Audited.java", "RefundTools.java");
        var results = new ArrayList<ExplorationReport>();
        try (var loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, getClass().getClassLoader())) {
            for (String name : List.of("com.example.support.BookingTools", "com.example.support.refund.RefundTools")) {
                var owner = loader.loadClass(name);
                assertSame(loader, owner.getClassLoader());
                var flat = ToolCallCheck.scan(owner);
                flat.verify();
                for (var method : flat.tools()) {
                    var tool = ToolCallCheck.inspect(owner, method.method());
                    var report = tool.explore();
                    assertFalse(report.truncated());
                    results.add(report);
                    if (List.of("calculateRefund", "issueRefund").contains(method.method())) {
                        String field = method.method().equals("issueRefund") ? "amountInEuros" : "days";
                        for (long number : List.of(-2147483649L, -2147483648L, 2147483647L, 2147483648L)) {
                            var input = ToolCallCheck.object(method.seed()).put(field, number).toString();
                            var observed = tool.probe(input);
                            if (number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) {
                                assertEquals(BINDING_FAILED, observed.status(), observed.toString());
                                assertTrue(report.bindingFailures().stream().flatMap(t -> t.requests().stream())
                                        .anyMatch(r -> r.input().equals(input)));
                            } else {
                                observed.requireExactInteger(field);
                            }
                        }
                    }
                }
            }
        }
        assertEquals(4, results.size());
        assertEquals(2, results.stream().filter(r -> !r.bindingFailures().isEmpty()).count());
        var pins = Files.readAllLines(Path.of("src/test/resources/upstream.txt")).stream()
                .filter(line -> line.contains("/langchain4j/langchain4j/")).toList();
        var evidence = new Evidence(System.getProperty("langchain4j.version"), pins, results);
        new ObjectMapper().writerWithDefaultPrettyPrinter()
                .writeValue(Path.of("target/langchain4j-exploration.json").toFile(), evidence);
    }
}
