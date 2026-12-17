package dev.toolcallcheck;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.tool.annotation.Tool;

import static dev.toolcallcheck.ToolCallCheck.Status.BOUND;
import static dev.toolcallcheck.ToolCallCheck.Status.SCHEMA_REJECTED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Replays spring-projects/spring-ai#7656 on the release and the proposed fix. */
@EnabledIfSystemProperty(named = "tested.version", matches = "2\\.1\\.0|2\\.1\\.1-SNAPSHOT")
class SpringSchemaReplayTest {
    static class Left {
        record Filter(String label, List<Filter> children) {}
        record Wrapper(List<Filter> filters, List<Wrapper> nested) {}
        record Request(Wrapper wrapper) {}
    }

    static class Right {
        record Filter(String code, List<Filter> children) {}
        record Wrapper(List<Filter> filters, List<Wrapper> nested) {}
        record Request(Wrapper wrapper) {}
    }

    public static class Search {
        @Tool
        public String byCode(Right.Request right) {
            throw new AssertionError("Tool body ran");
        }

        @Tool
        public String combined(Left.Request left, Right.Request right) {
            throw new AssertionError("Tool body ran");
        }
    }

    private static final String RIGHT = """
            "right":{"wrapper":{"filters":[{"%s":"GB","children":[]}],"nested":[]}}
            """;
    private static final String BOTH = """
            {"left":{"wrapper":{"filters":[{"label":"UK","children":[]}],"nested":[]}},%s}
            """;

    @Test
    void compareTheRightFilterAloneAndAlongsideAnotherRecursiveType() {
        var single = ToolCallCheck.inspect(Search.class, "byCode");
        var combined = ToolCallCheck.inspect(Search.class, "combined");
        var code = RIGHT.formatted("code");
        var label = RIGHT.formatted("label");

        var control = single.probe("{" + code + "}");
        assertEquals(BOUND, control.status(), control::toString);
        assertEquals("GB", receivedCode(control));
        assertEquals(SCHEMA_REJECTED, single.probe("{" + label + "}").status());

        var valid = combined.probe(BOTH.formatted(code));
        var invalid = combined.probe(BOTH.formatted(label));
        System.out.printf("Spring AI %s | combined: right.code=%s, right.label=%s%n",
                System.getProperty("tested.version"), valid.status(), invalid.status());

        if ("2.1.0".equals(System.getProperty("tested.version"))) {
            assertEquals(SCHEMA_REJECTED, valid.status(), valid::toString);
            assertEquals(BOUND, invalid.status(), invalid::toString);
            assertNull(receivedCode(invalid));
        } else {
            assertEquals(BOUND, valid.status(), valid::toString);
            var left = (Left.Request) valid.arguments().get("left");
            assertEquals("UK", left.wrapper().filters().get(0).label());
            assertEquals("GB", receivedCode(valid));
            assertEquals(SCHEMA_REJECTED, invalid.status(), invalid::toString);
        }
    }

    private static String receivedCode(ToolCallCheck.Observation observation) {
        var right = (Right.Request) observation.arguments().get("right");
        return right.wrapper().filters().get(0).code();
    }
}
