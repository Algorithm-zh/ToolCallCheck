package dev.toolcallcheck;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Map;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.method.MethodToolCallback;
import org.springframework.ai.tool.support.ToolDefinitions;

record SpringBinding(Method method, ToolDefinition definition) implements ToolBinding {
    SpringBinding(Method method) {
        this(method, ToolDefinitions.from(method));
    }

    public String name() {
        return definition.name();
    }

    public String schema() {
        return definition.inputSchema();
    }

    public void invoke(Object receiver, String input) {
        var callback = MethodToolCallback.builder().toolDefinition(definition)
                .toolObject(receiver).toolMethod(method)
                .toolCallResultConverter((value, type) -> "null").build();
        callback.call(input, new ToolContext(Map.of("toolcallcheck", true)));
    }

    public String wireName(Parameter parameter) {
        return ToolContext.class.isAssignableFrom(parameter.getType()) ? null : parameter.getName();
    }
}
