package dev.toolcallcheck;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.HashMap;
import java.util.Map;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolMemoryId;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.ToolSpecifications;
import dev.langchain4j.invocation.InvocationContext;
import dev.langchain4j.invocation.InvocationParameters;
import dev.langchain4j.invocation.LangChain4jManaged;
import dev.langchain4j.service.tool.DefaultToolExecutor;

record LangChainBinding(Method method, ToolSpecification specification) implements ToolBinding {
    LangChainBinding(Method method) {
        this(method, checkedSpecification(method));
    }

    private static ToolSpecification checkedSpecification(Method method) {
        // Check before schema generation can collapse two Java slots into one property.
        var names = new HashMap<String, String>();
        for (Parameter parameter : method.getParameters()) {
            String name = exposedName(parameter);
            if (name == null) continue;
            String first = names.putIfAbsent(name, parameter.getName());
            if (first != null) {
                String tool = method.getAnnotation(Tool.class).name();
                throw new ToolCallCheck.DuplicateParameter(tool.isBlank() ? method.getName() : tool,
                        name, first, parameter.getName());
            }
        }
        return ToolSpecifications.toolSpecificationFrom(method);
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
        var context = InvocationContext.builder().chatMemoryId("toolcallcheck")
                .invocationParameters(new InvocationParameters()).managedParameters(Map.of()).build();
        executor.executeWithContext(request, context);
    }

    public String wireName(Parameter parameter) {
        return exposedName(parameter);
    }

    private static String exposedName(Parameter parameter) {
        if (parameter.isAnnotationPresent(ToolMemoryId.class) || parameter.getType() == InvocationContext.class
                || InvocationParameters.class.isAssignableFrom(parameter.getType())
                || LangChain4jManaged.class.isAssignableFrom(parameter.getType())) {
            return null;
        }
        P annotation = parameter.getAnnotation(P.class);
        return annotation != null && !annotation.name().isBlank() ? annotation.name() : parameter.getName();
    }
}
