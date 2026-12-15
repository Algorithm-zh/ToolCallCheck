package dev.toolcallcheck;

import java.util.List;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolMemoryId;
import dev.langchain4j.invocation.InvocationContext;
import org.junit.jupiter.api.Test;

import static dev.toolcallcheck.ToolCallCheck.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class LangChainTest {
    public static class Search {
        @Tool(name = "find", value = "Search a catalogue")
        public String search(String query, @P(name = "limit", required = false, defaultValue = "10") int size,
                             @ToolMemoryId String memoryId, InvocationContext context) {
            throw new AssertionError("Real method ran");
        }

        @Tool
        public String tags(List<String> tags) {
            throw new AssertionError("Real method ran");
        }

        @Tool
        public String ping() {
            throw new AssertionError("Real method ran");
        }
    }

    @Test
    void bindsWireNamesAndDefaultsButHidesContext() {
        var check = ToolCallCheck.inspect(Search.class, "search");
        var results = check.omissions("{\"query\":\"java\",\"limit\":5}");
        assertEquals(SCHEMA_REJECTED, results.get("query").status());
        var omitted = results.get("limit");
        assertEquals(BOUND, omitted.status());
        assertEquals(java.util.Map.of("query", "java", "limit", 10), omitted.arguments());
        assertEquals(5, check.probe("{\"query\":\"java\",\"limit\":5}").arguments().get("limit"));
        assertEquals(BINDING_FAILED, check.probe("{\"query\":\"java\",\"limit\":2147483648}").status());
        assertEquals("find", check.explore().tool());
    }

    @Test
    void scansCollectionsAndEmptyTools() {
        var tags = ToolCallCheck.inspect(Search.class, "tags");
        assertEquals(List.of("a", "b"), tags.probe("{\"tags\":[\"a\",\"b\"]}").arguments().get("tags"));
        assertEquals(BOUND, ToolCallCheck.inspect(Search.class, "ping").probe("{}").status());
        var report = ToolCallCheck.scan(Search.class);
        assertEquals(3, report.tools().size());
        report.verify();
    }
}
