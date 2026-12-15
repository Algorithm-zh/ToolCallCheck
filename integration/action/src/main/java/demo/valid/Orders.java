package demo.valid;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class Orders {
    @Tool(description = "Find order")
    public String find(String id, @ToolParam(required = false) Boolean detail) {
        throw new AssertionError("Tool body ran");
    }
}
