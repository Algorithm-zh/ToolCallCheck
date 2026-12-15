package demo.broken;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class Media {
    @Tool(description = "Find order")
    public String find(String id, @ToolParam(required = false) boolean detail) {
        throw new AssertionError("Tool body ran");
    }

    @Tool(description = "Music")
    public String play(String prompt, @ToolParam(description = "Optional lyrics") String lyrics) {
        throw new AssertionError("Tool body ran");
    }
}
