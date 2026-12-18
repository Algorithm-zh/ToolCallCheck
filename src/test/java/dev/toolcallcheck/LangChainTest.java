package dev.toolcallcheck;

import java.util.List;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolMemoryId;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.invocation.InvocationParameters;
import dev.langchain4j.invocation.LangChain4jManaged;
import org.junit.jupiter.api.Test;

import static dev.toolcallcheck.ToolCallCheck.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class LangChainTest {
    static class Injected {
        @Tool
        public void lookup(String id, @P(name = "id") InvocationParameters params,
                           @P(name = "id") LangChain4jManaged managed) {
            throw new AssertionError("Real method ran");
        }
    }

    @Test
    void injectedAliasesDoNotMaskTheModelArgument() {
        var check = ToolCallCheck.inspect(Injected.class, "lookup");
        var result = check.probe("{\"id\":\"101\"}");
        assertEquals(BOUND, result.status(), result.detail());
        assertEquals(java.util.Map.of("id", "101"), result.arguments());
    }

    public static class Routes {
        @Tool(name = "route")
        public String plan(@P(name = "city") String from, @P(name = "city") String to) {
            throw new AssertionError("Real method ran");
        }

        @Tool
        public String mixed(@P(name = "to") String from, String to) {
            throw new AssertionError("Real method ran");
        }

        @Tool
        public String weather(String city, @ToolMemoryId @P(name = "city") String memoryId) {
            throw new AssertionError("Real method ran");
        }
    }

    @Test
    void reportsBothParametersBeforeANameCollisionCanHideAnArgument() {
        var ex = assertThrows(IllegalArgumentException.class, () -> ToolCallCheck.inspect(Routes.class, "plan"));
        assertEquals("Tool 'route' exposes 'city' for both 'from' and 'to'", ex.getMessage());
        var report = ToolCallCheck.scan(Routes.class);
        assertEquals(List.of(ScanReport.Outcome.FAILED, ScanReport.Outcome.FAILED, ScanReport.Outcome.PASSED),
                report.tools().stream().map(ScanReport.ToolResult::outcome).toList());
        assertEquals("Tool 'mixed' exposes 'to' for both 'from' and 'to'", report.tools().get(0).detail());
        assertTrue(report.tools().get(0).requests().isEmpty());
        assertThrows(AssertionError.class, report::verify);
    }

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
