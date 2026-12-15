package dev.toolcallcheck;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import static org.junit.jupiter.api.Assertions.*;

class ToolScanTest {
    public enum Size { SMALL, LARGE }
    public record Filter(Size size, List<Integer> counts) {}

    public static class Inventory {
        @Tool(description = "Find by category")
        public String find(String category, @ToolParam(required = false) boolean archived,
                           @ToolParam(required = false) String hint) { throw new AssertionError(); }
        @Tool(description = "Filter items")
        public String filter(Filter filter, ToolContext context) { throw new AssertionError(); }
        @Tool(description = "Count items")
        public int count() { throw new AssertionError(); }
        public void helper() { throw new AssertionError(); }
    }

    public static class Fixed {
        @Tool(description = "Find by category")
        public String find(String category, @ToolParam(required = false) Boolean archived) {
            throw new AssertionError();
        }
    }

    public static class Unsupported {
        @Tool public static void danger() { throw new AssertionError(); }
        @Tool public void list(String tag) { throw new AssertionError(); }
        @Tool public void list(int count) { throw new AssertionError(); }
        @Tool public void valid(boolean enabled) { throw new AssertionError(); }
    }

    public static class Flags {
        @Tool public void select(String key, @ToolParam(required = false) boolean first,
                                 @ToolParam(required = false) int second,
                                 @ToolParam(required = false) String note) { throw new AssertionError(); }
    }

    public static class TypedIds {
        @Tool public void select(UUID id) { throw new AssertionError(); }
    }

    @Test
    void reduceThePayloadWithoutChangingWhichOmissionCausedTheFailure() throws Exception {
        var report = ToolCallCheck.scan(Flags.class);
        var result = report.tools().get(0);
        assertEquals(Set.of("first", "second"), result.failures().keySet());
        assertEquals(5, result.requests().size());
        var check = ToolCallCheck.inspect(Flags.class, "select");
        for (String field : List.of("first", "second")) {
            var reduced = result.failures().get(field);
            var json = new ObjectMapper().readTree(reduced.input());
            assertTrue(json.has("key"));
            assertFalse(json.has("note"));
            assertFalse(json.has(field));
            assertTrue(json.has(field.equals("first") ? "second" : "first"));
            assertEquals(ToolCallCheck.Status.BINDING_FAILED, check.probe(reduced.input()).status());
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of("target/toolcallcheck-scan.json"), report.toJson());
    }

    @Test
    void invalidSyntheticBaselineIsNeitherSuccessNorAnOmissionFinding() {
        var report = ToolCallCheck.scan(TypedIds.class);
        assertEquals(ScanReport.Outcome.SKIPPED, report.tools().get(0).outcome());
        assertThrows(AssertionError.class, report::verify);
    }

    @Test
    void automaticDiscoveryReportsOnlyRealOmissionFailures() {
        var report = ToolCallCheck.scan(Inventory.class);
        assertEquals(3, report.tools().size());
        assertEquals(List.of("count", "filter", "find"),
                report.tools().stream().map(ScanReport.ToolResult::method).toList());
        var result = report.tools().get(2);
        assertEquals(ScanReport.Outcome.FAILED, result.outcome());
        assertEquals(Set.of("archived"), result.failures().keySet());
        var failure = result.failures().get("archived");
        assertFalse(failure.input().contains("archived"));
        assertEquals(ToolCallCheck.Status.BINDING_FAILED,
                ToolCallCheck.inspect(Inventory.class, "find").probe(failure.input()).status());
        var error = assertThrows(AssertionError.class, report::verify);
        assertTrue(error.getMessage().contains("archived"));
        assertTrue(error.getMessage().contains(failure.input()));
    }

    @Test
    void validControlsAreCountedAndContextIsExcluded() throws Exception {
        var report = ToolCallCheck.scan(Inventory.class);
        assertEquals(1, report.tools().get(0).requests().size());
        var filter = report.tools().get(1);
        assertEquals(ScanReport.Outcome.PASSED, filter.outcome(), filter.detail());
        assertEquals(2, filter.requests().size());
        var input = new ObjectMapper().readTree(filter.seed());
        assertFalse(input.has("context"));
        assertTrue(input.at("/filter/counts/0").isInt());
        assertTrue(Set.of("SMALL", "LARGE").contains(input.at("/filter/size").asText()));
        var control = ToolCallCheck.scan(Fixed.class);
        control.verify();
        assertEquals(3, control.tools().get(0).requests().size());
        assertEquals(ToolCallCheck.Status.SCHEMA_REJECTED, control.tools().get(0).requests().get(1).status());
    }

    @Test
    void unsupportedSignaturesAndEmptyClassesCannotPassSilently() {
        var report = ToolCallCheck.scan(Unsupported.class);
        assertEquals(4, report.tools().size());
        assertEquals(Map.of(ScanReport.Outcome.SKIPPED, 3L, ScanReport.Outcome.PASSED, 1L),
                report.tools().stream().collect(Collectors.groupingBy(ScanReport.ToolResult::outcome, Collectors.counting())));
        assertThrows(AssertionError.class, report::verify);
        assertThrows(IllegalArgumentException.class, () -> ToolCallCheck.scan(String.class));
    }

    @Test
    void repeatableMachineReadableOutput() throws Exception {
        String json = ToolCallCheck.scan(Inventory.class).toJson();
        assertEquals(json, ToolCallCheck.scan(Inventory.class).toJson());
        var tree = new ObjectMapper().readTree(json);
        assertEquals("FAILED", tree.at("/tools/2/outcome").asText());
        assertEquals("BINDING_FAILED", tree.at("/tools/2/failures/archived/status").asText());
        assertFalse(json.contains("\"arguments\""));
    }
}
