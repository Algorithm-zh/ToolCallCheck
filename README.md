# ToolCallCheck

[![Spring AI contracts](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/test.yml/badge.svg)](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/test.yml)
[![MIT](https://img.shields.io/badge/license-MIT-145c50)](LICENSE)
[简体中文](README.zh-CN.md) · [Releases](https://github.com/Algorithm-zh/ToolCallCheck/releases) · [Changelog](CHANGELOG.md)

**Test what a Java tool actually receives when an AI agent sends valid JSON.**

Two IDs differ by one. Both satisfy the tool schema. Bind them to a Java `double` and the method receives the same number twice. ToolCallCheck makes that loss of information visible in a local JUnit test.

![Two valid IDs become the same Java argument](docs/preview.png)

[Download the offline report](https://github.com/Algorithm-zh/ToolCallCheck/releases/latest/download/toolcallcheck.html) and switch between the original signatures and their controls. The report contains five examples with ten recorded outcomes. Its labels are in Chinese.

## Run the examples

Use JDK 21 and Maven 3.9. The library targets Java 17. No LLM, API key or running application is required.

```sh
git clone https://github.com/Algorithm-zh/ToolCallCheck.git
cd ToolCallCheck
mvn clean verify
```

Open `target/toolcallcheck.html` in a browser. It is regenerated from [the demo tests](src/test/java/dev/toolcallcheck/DemoTest.java). Expected failures in the examples are asserted by those tests.

## Use in a Spring AI project

Run `mvn install` in this checkout first. Releases are hosted on GitHub. The artifact is not published to Maven Central. Enable compiler parameter names with `-parameters` in the application and declare the test dependency.

```xml
<dependency>
  <groupId>io.github.algorithm-zh</groupId>
  <artifactId>toolcallcheck</artifactId>
  <version>0.1.0</version>
  <scope>test</scope>
</dependency>
```

### Verify that the model can omit an optional field

```java
import dev.toolcallcheck.ToolCallCheck;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

class OrderContractTest {
    public static class Orders {
        @Tool(description = "Look up an order")
        public String find(String id, @ToolParam(required = false) boolean detail) {
            throw new AssertionError("The tool body should never run");
        }
    }

    @Test
    void canOmitDetail() {
        ToolCallCheck.inspect(Orders.class, "find")
            .verify("{\"id\":\"7\",\"detail\":false}", "detail");
    }
}
```

This test deliberately fails. Removing `detail` produces a schema-valid request that Java cannot bind to a primitive. Change `boolean` to `Boolean` and rerun it. Your application still needs to decide what a missing value means.

### Check two requests that should stay distinct

```java
ToolCallCheck.inspect(Examples.class, "lossy")
    .distinguish("{\"id\":9007199254740992}", "{\"id\":9007199254740993}")
    .requireDistinct();
```

This example uses the [test fixtures](src/test/java/dev/toolcallcheck/Examples.java). Switching both the wire representation and parameter type to strings preserves the IDs. The [full test](src/test/java/dev/toolcallcheck/IntentTest.java) includes the passing control.

## What gets checked

| API | Behavior |
| --- | --- |
| `probe(json)` | Validate one request, then capture the bound arguments or a diagnostic. |
| `omissions(seed)` | Drop each supplied top-level field once and return the observations by field. |
| `verify(seed, fields...)` | Require schema-valid omissions to bind. Named fields must also be optional, even when the schema says otherwise. |
| `distinguish(a, b)` | Compare bound values. If either request fails, return UNCOMPARABLE. |
| `allowExplicitNull(field)` | Return a modified test contract allowing explicit null, independently of whether the key is required. |

The library reads Spring AI's tool definition, validates JSON with networknt, then passes accepted inputs through `MethodToolCallback`. Mockito records the typed arguments at the receiver. The tool body is skipped. No provider-specific schema rewriting, result conversion or business behavior is tested.

Use trusted local classes and synthetic inputs. Class initialization and DTO deserializers can still run. Diagnostics can contain supplied data. Methods must be declared directly, public, overridable, uniquely named and annotated with `@Tool`. Comparisons use `Objects.deepEquals` on individual arguments, so DTOs need value equality. Hidden `ToolContext` values are excluded.

## Evidence and scope

- [Spring AI #6723](https://github.com/spring-projects/spring-ai/issues/6723) inspired the primitive regression test. A direct framework call reproduces the failure independently of this library.
- [Spring AI #6046](https://github.com/spring-projects/spring-ai/issues/6046) motivated the missing-versus-null example. The default schema rejects null. A deliberately relaxed contract exposes the collision.
- [Independent fixture](src/test/java/dev/toolcallcheck/TravelToolsIT.java) compiles a pinned Microsoft sample after checking its SHA-256. [Reproduction steps](README.zh-CN.md#复跑独立源码验证) are separate from the default suite. The music and 3D examples use reconstructed signatures, not live applications.

CI checks Spring AI 1.1.5, 2.0.0 and 2.1.0. To run one version locally, use `mvn "-Dspring-ai.version=2.0.0" clean verify`.

## License

[MIT](LICENSE)
