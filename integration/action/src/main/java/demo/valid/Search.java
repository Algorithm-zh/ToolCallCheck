package demo.valid;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

public class Search {
    @Tool("Find products")
    public String search(String query, @P(required = false, defaultValue = "10") int limit) {
        throw new AssertionError("Tool body ran");
    }
}
