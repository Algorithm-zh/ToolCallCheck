package dev.toolcallcheck;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Arrays;

interface ToolBinding {
    String SPRING = "org.springframework.ai.tool.annotation.Tool";
    String LANGCHAIN = "dev.langchain4j.agent.tool.Tool";

    // Keep the unselected framework out of class loading in single-framework applications.
    static boolean annotated(Method method, String type) {
        return Arrays.stream(method.getDeclaredAnnotations())
                .anyMatch(a -> a.annotationType().getName().equals(type));
    }

    static boolean supports(Method method) {
        return annotated(method, SPRING) || annotated(method, LANGCHAIN);
    }

    static ToolBinding create(Method method) {
        if (annotated(method, SPRING) && annotated(method, LANGCHAIN)) {
            throw new IllegalArgumentException("Choose one @Tool annotation on " + method);
        }
        return annotated(method, SPRING) ? new SpringBinding(method) : new LangChainBinding(method);
    }

    String name();
    String schema();
    void invoke(Object receiver, String input);
    /** Null denotes a framework-injected argument. */
    String wireName(Parameter parameter);
}
