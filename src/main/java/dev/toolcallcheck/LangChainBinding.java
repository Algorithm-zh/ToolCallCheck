package dev.toolcallcheck;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolMemoryId;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.ToolSpecifications;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.service.tool.DefaultToolExecutor;

record LangChainBinding(Method method, ToolSpecification specification) implements ToolBinding {
    LangChainBinding(Method method) {
        this(method, ToolSpecifications.toolSpecificationFrom(method));
    }

    public String name() {
        return specification.name();
    }

    public String schema() {
        if (specification.parameters() == null) {
            return "{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}";
        }
        return ToolCallCheck.object(specification.toJson()).required("parameters").toString();
    }

    public void invoke(Object receiver, String input) {
        var request = ToolExecutionRequest.builder().name(name()).arguments(input).build();
        var executor = DefaultToolExecutor.builder().object(receiver)
                .originalMethod(method).methodToInvoke(method)
                .wrapToolArgumentsExceptions(true).propagateToolExecutionExceptions(true).build();
        executor.execute(request, "toolcallcheck");
    }

    public String wireName(Parameter parameter) {
        if (parameter.isAnnotationPresent(ToolMemoryId.class) || parameter.getType() == InvocationContext.class) {
            return null;
        }
        P annotation = parameter.getAnnotation(P.class);
        return annotation != null && !annotation.name().isBlank() ? annotation.name() : parameter.getName();
    }
}
