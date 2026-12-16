package example;

import dev.langchain4j.agent.tool.P;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

public class Orders {
    @Tool(name = "lookup")
    public void lookupById(Integer id) { throw new AssertionError(); }

    @Tool
    public void search(String query, Boolean detail) { throw new AssertionError(); }

    @dev.langchain4j.agent.tool.Tool
    public void page(@P(required = false, defaultValue = "20") int size) { throw new AssertionError(); }

    @Tool
    public void track(double id) { throw new AssertionError(); }

    @Tool
    public void count(Long limit, @ToolParam(required = false) String note) { throw new AssertionError(); }

    @Tool
    public void health() { throw new AssertionError(); }
}
