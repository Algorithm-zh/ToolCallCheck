package dev.toolcallcheck;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static dev.toolcallcheck.IntentTest.*;
import static dev.toolcallcheck.ToolCallCheck.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoTest {
    private record Display(Status status, String input, String output) {
        // Format on the JVM so a browser cannot round a captured long via JavaScript Number.
        static Display from(Observation observation) {
            try {
                String output = observation.status() == Status.BOUND
                        ? new ObjectMapper().writerWithDefaultPrettyPrinter().writeValueAsString(observation.arguments())
                        : observation.detail();
                return new Display(observation.status(), observation.input(), output);
            } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    private record Run(String label, String schema, String result, List<Display> observations) {}
    private record Example(String title, String headline, String note, List<Run> runs) {}

    private static Run pair(String label, ToolCallCheck check, String a, String b) {
        var compared = check.distinguish(a, b);
        return new Run(label, check.inputSchema(), compared.verdict().name(), List.of(Display.from(compared.left()), Display.from(compared.right())));
    }

    private static Run omission(String label, ToolCallCheck check, String seed, String field) {
        var omitted = check.omissions(seed).get(field);
        return new Run(label, check.inputSchema(), omitted.status().name(), List.of(Display.from(check.probe(seed)), Display.from(omitted)));
    }

    @Test
    void writeReplayReport() throws Exception {
        var update = inspect(Examples.class, "update");
        String order = "{\"id\":\"7\",\"detail\":false}";
        var spring = inspect(MigrationTest.Original.class, "orders");
        var langChain = inspect(MigrationTest.Migrated.class, "orders");
        String first = "{\"id\":9007199254740992.0,\"limit\":5}";
        String next = "{\"id\":9007199254740993.0,\"limit\":5}";
        var examples = List.of(
            new Example("大整数 ID", "两条不同的请求，Java 收到同一个 ID",
                "合成用例。两个整数只差 1，都符合数字类型的约束。double 在这个范围内无法逐个表示整数。将标识符以字符串传递即可保留差异。",
                List.of(pair("使用 double", inspect(Examples.class, "lossy"),
                                "{\"id\":9007199254740992}", "{\"id\":9007199254740993}"),
                        pair("改用 String", inspect(Examples.class, "exact"),
                                "{\"id\":\"9007199254740992\"}", "{\"id\":\"9007199254740993\"}"))),
            new Example("可选布尔值", "省略合法参数后，反射调用失败",
                "根据 Spring AI #6723 构造。先提交完整请求，再移除 detail。改用 Boolean 后，开发者仍需决定 null 对业务意味着什么。",
                List.of(omission("使用 boolean", inspect(ToolCallCheckTest.Orders.class, "find"), order, "detail"),
                        omission("改用 Boolean", inspect(ToolCallCheckTest.Orders.class, "boxed"), order, "detail"))),
            new Example("目录更新", "保持原位置，还是移到根目录？",
                "根据 Spring AI #6046 改写。默认定义允许省略 parentId，却不接受显式 null。第二组仅在测试中放宽约束，观察两种意图的实参。第三组用明确的操作名保留差别。",
                List.of(pair("默认定义", update, MISSING, CLEAR),
                        pair("允许 null · 手动覆盖", update.allowExplicitNull("parentId"), MISSING, CLEAR),
                        pair("显式操作", inspect(Examples.class, "explicit"),
                                "{\"id\":\"7\",\"action\":\"KEEP\"}", "{\"id\":\"7\",\"action\":\"CLEAR\"}"))),
            new Example("纯音乐请求", "歌词标为可选，省略后却无法通过校验",
                "按 MateClaw 的参数形状构造，未运行原应用。完整请求可绑定。省略 lyrics 时，默认生成的 Schema 仍要求提供歌词。",
                List.of(omission("默认必填", inspect(Examples.class, "music"), MUSIC, "lyrics"),
                        omission("显式可选", inspect(Examples.class, "optionalLyrics"), MUSIC, "lyrics"))),
            new Example("文字生成 3D", "去掉参考图片，能否只用文字生成？",
                "按 MateClaw 的参数形状构造，未运行原应用。仅移除 imageUrl，保留其余参数。此处验证框架定义，不推断供应商会如何处理请求。",
                List.of(omission("省略 imageUrl", inspect(Examples.class, "model3d"), MODEL, "imageUrl"))),
            new Example("long 精度", "同一个 long 参数，多写 .0 会怎样？",
                "两条请求的 ID 相差 1。带 .0 的数字仍符合整数约束，但两套绑定器都把它们读成了同一个值。切换到整数写法，确认方法实际收到了两个不同的 ID。",
                List.of(pair("Spring AI · 小数", spring, first, next),
                        pair("LangChain4j · 小数", langChain, first, next),
                        pair("Spring AI · 整数", spring, first.replace(".0,", ","), next.replace(".0,", ",")),
                        pair("LangChain4j · 整数", langChain, first.replace(".0,", ","), next.replace(".0,", ","))))
        );
        var outcomes = examples.stream().flatMap(e -> e.runs().stream()).map(Run::result).toList();
        assertEquals(List.of("COLLISION", "DISTINCT", "BINDING_FAILED", "BOUND", "UNCOMPARABLE",
                "COLLISION", "DISTINCT", "SCHEMA_REJECTED", "BOUND", "SCHEMA_REJECTED",
                "COLLISION", "COLLISION", "DISTINCT", "DISTINCT"), outcomes);
        String version = MethodVersion.current();
        String data = new ObjectMapper().writeValueAsString(examples).replace("<", "\\u003c");
        try (var in = Objects.requireNonNull(getClass().getResourceAsStream("/report.html"))) {
            String html = new String(in.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("__LANGCHAIN__", System.getProperty("langchain4j.version", "1.18.0"))
                    .replace("__VERSION__", version).replace("__EXAMPLES__", data);
            assertTrue(html.contains("9007199254740993") && html.contains(version));
            Files.writeString(Path.of("target/toolcallcheck.html"), html);
        }
    }

    private static class MethodVersion {
        static String current() {
            var actual = org.springframework.ai.tool.method.MethodToolCallback.class.getPackage().getImplementationVersion();
            String expected = System.getProperty("tested.version");
            if (actual != null && expected != null) assertEquals(expected, actual);
            return Objects.requireNonNullElse(actual, Objects.requireNonNullElse(expected, "unknown"));
        }
    }
}
