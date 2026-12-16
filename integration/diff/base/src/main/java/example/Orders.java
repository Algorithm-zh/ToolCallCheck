package example;

import dev.langchain4j.agent.tool.P;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class Orders {
    @Tool(name = "lookup")
    public void find(Long id) { throw new AssertionError(); }

    @Tool
    public void search(String query, @ToolParam(required = false) Boolean detail) { throw new AssertionError(); }

    @dev.langchain4j.agent.tool.Tool
    public void page(@P(required = false, defaultValue = "10") int size) { throw new AssertionError(); }

    @Tool
    public void track(long id) { throw new AssertionError(); }

    @Tool
    public void count(Integer limit) { throw new AssertionError(); }

    @Tool
    public void ping() { throw new AssertionError(); }
}
