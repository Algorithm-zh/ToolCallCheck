package dev.toolcallcheck;

import java.util.List;
import java.util.Map;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import static dev.toolcallcheck.ExplorationReport.Kind.*;
import static dev.toolcallcheck.ToolCallCheck.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class ExplorationTest {
    public record Contact(@ToolParam(required = false) String email, @ToolParam(required = false) String phone) {
        public Contact {
            if (email == null && phone == null) throw new IllegalArgumentException("No contact channel");
        }
    }

    public static class Tools {
        @Tool public void send(List<Contact> contacts) { throw new AssertionError(); }
        @Tool public void rows(List<Map<String, String>> rows) { throw new AssertionError(); }
        @Tool public void sum(int qty) { throw new AssertionError(); }
        @Tool public void ids(List<Double> ids) { throw new AssertionError(); }
        @Tool public void exact(long key) { throw new AssertionError(); }
        @Tool public void optional(@ToolParam(required = false) String value) { throw new AssertionError(); }
    }

    @Test
    void findsAContractThatOnlyBreaksForTwoMissingFieldsInsideAnArray() throws Exception {
        var check = ToolCallCheck.inspect(Tools.class, "send");
        ToolCallCheck.scan(Tools.class).tools().stream().filter(t -> t.method().equals("send"))
                .forEach(t -> assertEquals(ScanReport.Outcome.PASSED, t.outcome()));
        var report = check.explore();
        var pair = report.bindingFailures().stream().filter(t -> t.kind() == OMIT_PAIR).findFirst().orElseThrow();
        assertEquals(List.of("/contacts/0/email", "/contacts/0/phone"), pair.paths());
        assertEquals("{\"contacts\":[{}]}", pair.requests().get(0).input());
        assertEquals(BINDING_FAILED, check.probe(pair.requests().get(0).input()).status());
        assertTrue(report.bindingFailures().stream().noneMatch(t -> t.kind() == OMIT));
        assertTrue(report.trials().stream().anyMatch(t -> t.kind() == EMPTY_ARRAY));
        assertTrue(assertThrows(AssertionError.class, report::verify).getMessage().contains("/contacts/0/email"));
        assertFalse(new ObjectMapper().readTree(report.toJson()).path("truncated").asBoolean());
    }

    @Test
    void tracksSignedOverflowOnlyWhenTheSchemaAllowsTheValue() {
        var check = ToolCallCheck.inspect(Tools.class, "sum");
        var report = check.explore();
        var invalid = report.bindingFailures().stream().flatMap(t -> t.requests().stream())
                .filter(r -> r.status() == BINDING_FAILED).map(ScanReport.Request::input).toList();
        assertTrue(invalid.contains("{\"qty\":2147483648}"));
        assertTrue(invalid.contains("{\"qty\":-2147483649}"));
        assertFalse(invalid.contains("{\"qty\":2147483647}"));
        assertTrue(report.collisions().isEmpty());
        assertFalse(report.truncated());
    }

    @Test
    void comparesTheTwoBoundNumericControlsAndKeepsBothOriginalLiterals() {
        var check = ToolCallCheck.inspect(Tools.class, "ids");
        var report = check.explore();
        var pair = report.collisions().stream().filter(t -> t.requests().get(0).input()
                .equals("{\"ids\":[9007199254740992]}")).findFirst().orElseThrow();
        assertEquals(List.of("/ids/0"), pair.paths());
        assertEquals("{\"ids\":[9007199254740993]}", pair.requests().get(1).input());
        assertTrue(pair.requests().stream().allMatch(r -> r.status() == BOUND));
        assertTrue(ToolCallCheck.inspect(Tools.class, "exact").explore().collisions().isEmpty());
        assertTrue(report.bindingFailures().isEmpty());
        report.verify();
    }

    @Test
    void escapesJsonPointerKeysAndNeverMixesArrayElements() {
        var check = ToolCallCheck.inspect(Tools.class, "rows");
        var report = check.explore("{\"rows\":[{\"x/y\":\"a\",\"~z\":\"b\"},{\"x/y\":\"c\"}]}");
        var pairs = report.trials().stream().filter(t -> t.kind() == OMIT_PAIR).toList();
        assertEquals(1, pairs.size());
        assertEquals(List.of("/rows/0/x~1y", "/rows/0/~0z"), pairs.get(0).paths());
        assertEquals("{\"rows\":[{},{\"x/y\":\"c\"}]}", pairs.get(0).requests().get(0).input());
        report.verify();
    }

    @Test
    void includesTheActualSchemaAndCanExploreAnExplicitNullOverride() throws Exception {
        var tool = ToolCallCheck.inspect(Tools.class, "optional").allowExplicitNull("value");
        var report = tool.explore();
        assertEquals(tool.inputSchema(), new ObjectMapper().readTree(report.toJson()).path("inputSchema").asText());
        assertEquals(BOUND, report.trials().get(1).requests().get(0).status());
        assertTrue(report.collisions().isEmpty());
        report.verify();
    }

    @Test
    void respectsBudgetAndNeverCountsPartialCoverageAsAPass() {
        var check = ToolCallCheck.inspect(Tools.class, "optional");
        var small = check.explore("{\"value\":\"a\"}", 1);
        assertEquals(1, small.trials().size());
        assertTrue(small.truncated());
        assertThrows(AssertionError.class, small::verify);
        var exact = check.explore("{\"value\":\"a\"}", 2);
        assertFalse(exact.truncated());
        assertEquals(EXPLICIT_NULL, exact.trials().get(1).kind());
        assertEquals(SCHEMA_REJECTED, exact.trials().get(1).requests().get(0).status());
        exact.verify();
        assertThrows(IllegalArgumentException.class, () -> check.explore("{}", 0));
        assertThrows(IllegalArgumentException.class, () -> check.explore("[]"));
        assertEquals(check.explore().toJson(), check.explore().toJson());
        assertFalse(check.explore().toJson().contains("\"arguments\""));
    }
}
