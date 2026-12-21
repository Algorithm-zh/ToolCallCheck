package example;

import dev.toolcallcheck.ToolCallCheck;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;

import static dev.toolcallcheck.ToolCallCheck.Status.BOUND;
import static org.junit.jupiter.api.Assertions.*;

public class OrderIdTest {
    private static final String FIRST = "{\"id\":9007199254740992}";
    private static final String NEXT  = "{\"id\":9007199254740993}";

    public static class Orders {
        @Tool
        public void track(long id) { throw new AssertionError("Tool body ran"); }

        @Tool
        public void rounded(double id) { throw new AssertionError("Tool body ran"); }
    }

    public static class LangChainOrders {
        @dev.langchain4j.agent.tool.Tool
        public void track(long id) { throw new AssertionError("Tool body ran"); }

        @dev.langchain4j.agent.tool.Tool
        public void rounded(double id) { throw new AssertionError("Tool body ran"); }
    }

    @Test
    void springAiPreservesBothIdsWithLong() {
        // Change track(long id) to track(double id) to see this assertion fail.
        ToolCallCheck.inspect(Orders.class, "track").probe(NEXT).requireExactInteger("id");
        ToolCallCheck.inspect(Orders.class, "track").probe(FIRST).requireExactInteger("id");
    }

    @Test
    void langChain4jPreservesBothIdsWithLong() {
        var check = ToolCallCheck.inspect(LangChainOrders.class, "track");
        check.probe(NEXT).requireExactInteger("id");
        check.probe(FIRST).requireExactInteger("id");
    }

    @Test
    void bothBindersAcceptTheSecondIdButRoundItWithDouble() {
        for (var type : new Class<?>[] {Orders.class, LangChainOrders.class}) {
            var check = ToolCallCheck.inspect(type, "rounded");
            check.probe(FIRST).requireExactInteger("id");
            var result = check.probe(NEXT);
            assertEquals(BOUND, result.status(), result.detail());
            assertEquals(9007199254740992d, result.arguments().get("id"));
            assertThrows(AssertionError.class, () -> result.requireExactInteger("id"));
        }
    }
}
