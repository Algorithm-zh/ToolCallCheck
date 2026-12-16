package dev.toolcallcheck;

import java.nio.file.Path;
import dev.langchain4j.agent.tool.P;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import static dev.toolcallcheck.ContractDiff.Kind.*;
import static dev.toolcallcheck.ToolCallCheck.inspect;
import static org.junit.jupiter.api.Assertions.*;

class ContractDiffTest {
    public static class Before {
        @Tool(name = "lookup") public void find(Long id) { throw new AssertionError(); }
        @Tool public void search(String query, @ToolParam(required = false) Boolean detail) { throw new AssertionError(); }
        @Tool public void ping() { throw new AssertionError(); }
        @dev.langchain4j.agent.tool.Tool
        public void page(@P(required = false, defaultValue = "10") int size) { throw new AssertionError(); }
    }

    public static class After {
        @Tool(name = "lookup") public void renamed(Integer id) { throw new AssertionError(); }
        @Tool public void search(String query, Boolean detail) { throw new AssertionError(); }
        @dev.langchain4j.agent.tool.Tool
        public void page(@P(required = false, defaultValue = "20") int size) { throw new AssertionError(); }
    }

    public static class Compatible {
        @Tool(name = "lookup") public void moved(long id, @ToolParam(required = false) String note) {
            throw new AssertionError();
        }
    }

    @Test void replayFindsChangesAfterSerialization(@TempDir Path temp) throws Exception {
        var base = ContractDiff.capture(inspect(Before.class, "find"), inspect(Before.class, "search"),
                inspect(Before.class, "ping"), inspect(Before.class, "page"));
        Path snapshot = temp.resolve("base.json");
        base.write(snapshot);
        var result = ContractDiff.read(snapshot).compare(inspect(After.class, "renamed"),
                inspect(After.class, "search"), inspect(After.class, "page"));
        assertEquals(4, result.regressions());
        var lookup = result.traces().get("lookup");
        assertTrue(lookup.before().contains("Long"));
        assertTrue(lookup.after().contains("Integer"));
        assertEquals("TOOL_REMOVED", result.traces().get("ping").calls().get(0).status());
        assertTrue(result.traces().get("page").calls().stream().anyMatch(c ->
                c.input().equals("{}") && c.before().get("size").equals("10") && c.after().get("size").equals("20")));
        assertEquals(result.replayed(), result.traces().values().stream().flatMap(t -> t.calls().stream())
                .filter(c -> !c.status().equals("TOOL_REMOVED")).count());
        Path file = temp.resolve("diff.json");
        result.write(file);
        var saved = new com.fasterxml.jackson.databind.ObjectMapper().readTree(file.toFile());
        assertTrue(saved.path("traces").path("search").path("afterSchema").asText().contains("detail"));
        assertTrue(result.changes().stream().anyMatch(c -> c.tool().equals("lookup")
                && c.kind() == BINDING_FAILED && c.input().equals("{\"id\":2147483648}")));
        assertTrue(result.changes().stream().anyMatch(c -> c.tool().equals("search")
                && c.kind() == SCHEMA_REJECTED && c.input().equals("{\"query\":\"sample\"}")));
        assertTrue(result.changes().stream().anyMatch(c -> c.tool().equals("ping") && c.kind() == TOOL_REMOVED));
        assertTrue(result.changes().stream().anyMatch(c -> c.tool().equals("page")
                && c.input().equals("{}") && c.kind() == VALUE_CHANGED));
        assertThrows(AssertionError.class, result::verify);
    }

    @Test void acceptsWideningAndNewOptionalFieldsWithTheSameExposedName() {
        var base = ContractDiff.capture(inspect(After.class, "renamed"));
        var result = base.compare(inspect(Compatible.class, "moved"), inspect(Before.class, "ping"));
        assertTrue(result.replayed() > 1);
        assertEquals(0, result.regressions());
        assertTrue(result.traces().get("lookup").calls().stream().allMatch(c -> c.status().equals("UNCHANGED")));
        result.verify();
    }

    @Test void oldFailuresAreNotRegressions() {
        var tool = inspect(After.class, "renamed");
        var result = ContractDiff.capture(tool).compare(tool);
        result.verify();
        assertEquals(0, result.changes().size());
    }

    @Test void refusesEmptyOrAmbiguousContracts() {
        var tool = inspect(Before.class, "find");
        assertThrows(IllegalArgumentException.class, ContractDiff::capture);
        assertThrows(IllegalArgumentException.class, () -> ContractDiff.capture(tool, tool));
        assertThrows(IllegalArgumentException.class, () -> ContractDiff.capture(tool).compare(tool, tool));
    }
}
