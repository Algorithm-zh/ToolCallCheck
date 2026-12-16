package dev.toolcallcheck;

import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.service.tool.DefaultToolExecutor;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DecimalBindingTest {
    public static class Echo {
        @Tool
        public String echo(BigDecimal amount) {
            return amount.toPlainString();
        }
    }

    // langchain4j/langchain4j#7612. Revisit the collision when upgrading the framework.
    @Test
    void matchesRawExecutorForTwoDistinctDecimalTokens() throws Exception {
        var executor = new DefaultToolExecutor(new Echo(), Echo.class.getMethod("echo", BigDecimal.class));
        var check = ToolCallCheck.inspect(Echo.class, "echo");
        String first = "{\"amount\":0.1}";
        String next = "{\"amount\":0.10000000000000001}";
        for (var input : new String[]{first, next, "{\"amount\":0.25}"}) {
            var request = ToolExecutionRequest.builder().name("echo").arguments(input).build();
            var observation = check.probe(input);
            assertEquals(ToolCallCheck.Status.BOUND, observation.status(), observation::toString);
            var captured = assertInstanceOf(BigDecimal.class, observation.arguments().get("amount"));
            assertEquals(executor.execute(request, "test"), captured.toPlainString());
        }
        var pair = check.distinguish(first, next);
        assertEquals(ToolCallCheck.Verdict.COLLISION, pair.verdict());
        assertEquals(new BigDecimal("0.1"), pair.right().arguments().get("amount"));
    }
}
