package dev.toolcallcheck;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import static dev.toolcallcheck.ToolCallCheck.Change.*;
import static org.junit.jupiter.api.Assertions.*;

class MigrationTest {
    public static class Original {
        @Tool(description = "Find orders")
        public String orders(long id, @ToolParam(required = false) Integer limit) {
            throw new AssertionError("Real method ran");
        }
    }

    public static class Migrated {
        @dev.langchain4j.agent.tool.Tool("Find orders")
        public String orders(long id, @P(required = false, defaultValue = "10") Integer limit) {
            throw new AssertionError("Real method ran");
        }
    }

    public static class Ambiguous {
        @Tool
        @dev.langchain4j.agent.tool.Tool
        public void run() { throw new AssertionError(); }
    }

    @Test
    void requiresOneAdapterPerMethod() {
        assertThrows(IllegalArgumentException.class, () -> ToolCallCheck.inspect(Ambiguous.class, "run"));
    }

    @Test
    void exactIntegerChecksTheInputEvenWhenBothToolsAgree() {
        var check = ToolCallCheck.inspect(Examples.class, "lossy");
        check.probe("{\"id\":9007199254740992}").requireExactInteger("id");
        var lossy = check.probe("{\"id\":9007199254740993}");
        assertThrows(AssertionError.class, () -> lossy.requireExactInteger("id"));
        assertThrows(IllegalArgumentException.class, () -> lossy.requireExactInteger("missing"));
        assertThrows(IllegalArgumentException.class, () -> check.probe("{\"id\":0.5}").requireExactInteger("id"));
    }

    @Test
    void replay() throws Exception {
        var spring = ToolCallCheck.inspect(Original.class, "orders");
        var langChain = ToolCallCheck.inspect(Migrated.class, "orders");
        var json = new ObjectMapper();
        var requests = List.of(
                "{\"id\":7,\"limit\":5}",
                "{\"id\":7}",
                "{\"id\":7,\"limit\":5,\"extra\":1}",
                "{\"id\":9007199254740993.0,\"limit\":5}",
                "{}",
                "{\"id\":9007199254740993,\"limit\":5}");
        var rows = requests.stream().map(input -> {
            var comparison = spring.compareWith(langChain, input);
            return new TreeMap<>(Map.of("spring", comparison.left(), "langchain4j", comparison.right(),
                    "verdict", comparison.verdict()));
        }).toList();
        assertEquals(ARGUMENTS_CHANGED, rows.get(1).get("verdict"));
        assertEquals(STATUS_CHANGED, rows.get(2).get("verdict"));
        assertEquals(UNCOMPARABLE, rows.get(4).get("verdict"));
        for (var check : List.of(spring, langChain)) {
            check.probe(requests.get(5)).requireExactInteger("id");
            var rounded = check.probe(requests.get(3));
            assertEquals(9007199254740992L, rounded.arguments().get("id"));
            assertThrows(AssertionError.class, () -> rounded.requireExactInteger("id"));
            assertThrows(AssertionError.class, () -> check.probe("{}").requireExactInteger("id"));
        }
        var report = new TreeMap<>(Map.of(
                "spring", System.getProperty("tested.version", "unknown"),
                "langchain4j", System.getProperty("langchain4j.version", "unknown"),
                "springSchema", json.readTree(spring.inputSchema()),
                "langchain4jSchema", json.readTree(langChain.inputSchema()),
                "cases", rows));
        json.writerWithDefaultPrettyPrinter().writeValue(Path.of("target/framework-comparison.json").toFile(), report);
        spring.compareWith(langChain, requests.get(0)).requireSameArguments();
        var drift = spring.compareWith(langChain, requests.get(1));
        assertThrows(AssertionError.class, drift::requireSameArguments);
        assertNull(drift.left().arguments().get("limit"));
        assertEquals(10, drift.right().arguments().get("limit"));
    }
}
