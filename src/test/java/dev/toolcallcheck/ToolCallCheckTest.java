package dev.toolcallcheck;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.tool.method.MethodToolCallback;
import org.springframework.ai.tool.support.ToolDefinitions;

import static dev.toolcallcheck.ToolCallCheck.Status.*;
import static org.junit.jupiter.api.Assertions.*;

class ToolCallCheckTest {
    public static class Orders {
        public Orders() { throw new AssertionError("constructor ran"); }
        @Tool(description = "Find order")
        public String find(String id, @ToolParam(required = false) boolean detail) {
            throw new AssertionError("business method ran");
        }
        @Tool(description = "Find order")
        public String boxed(String id, @ToolParam(required = false) Boolean detail) {
            throw new AssertionError("business method ran");
        }
        @Tool(description = "Add tags")
        public void tag(List<Long> ids, ToolContext context) {
            throw new AssertionError("business method ran");
        }
        @Tool public static void direct() { throw new AssertionError(); }
        @Tool public final void unmockable() { throw new AssertionError(); }
        public void plain() { throw new AssertionError(); }
    }

    public static class Minimal {
        @Tool(description = "Minimal example")
        public void find(@ToolParam(required = false) boolean detail) {
            throw new AssertionError("business method ran");
        }
    }

    @Test
    void reproduceWithoutTheLibrary() throws Exception {
        var method = Minimal.class.getMethod("find", boolean.class);
        var callback = MethodToolCallback.builder().toolMethod(method)
                .toolDefinition(ToolDefinitions.from(method)).toolObject(new Minimal()).build();
        assertThrows(IllegalArgumentException.class, () -> callback.call("{}"));
    }

    @Test
    void validJsonCanFailBinding() {
        var probe = ToolCallCheck.inspect(Orders.class, "find");
        var fail = probe.probe("{\"id\":\"7\"}");
        assertEquals(BINDING_FAILED, fail.status());
        assertTrue(fail.detail().contains("IllegalArgumentException"));
        assertEquals(false, probe.probe("{\"id\":\"7\",\"detail\":false}").arguments().get("detail"));
    }

    @Test
    void boxedParameterAcceptsMissingValue() {
        var result = ToolCallCheck.inspect(Orders.class, "boxed").probe("{\"id\":\"7\"}");
        assertEquals(BOUND, result.status());
        assertTrue(result.arguments().containsKey("detail"));
        assertNull(result.arguments().get("detail"));
    }

    @Test
    void rejectBeforeBinding() {
        var probe = ToolCallCheck.inspect(Orders.class, "find");
        for (String json : List.of("{}", "[]", "{\"id\":9}", "{\"id\":\"7\",\"typo\":true}")) {
            assertEquals(SCHEMA_REJECTED, probe.probe(json).status(), json);
        }
        for (String json : List.of("", "{", "{}{}", "{\"id\":1,\"id\":2}")) {
            assertEquals(INVALID_JSON, probe.probe(json).status(), json);
        }
    }

    @Test
    void realGenericConversionAndHiddenContext() {
        var probe = ToolCallCheck.inspect(Orders.class, "tag");
        var result = probe.probe("{\"ids\":[1,2]}");
        assertEquals(BOUND, result.status(), result.detail());
        assertEquals(List.of(1L, 2L), result.arguments().get("ids"));
        assertFalse(result.arguments().containsKey("context"));
    }

    @Test
    void refuseUnsafeOrMissingMethods() {
        for (String name : List.of("direct", "unmockable", "missing", "plain")) {
            assertThrows(IllegalArgumentException.class, () -> ToolCallCheck.inspect(Orders.class, name));
        }
    }
}
