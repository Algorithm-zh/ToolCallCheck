# ToolCallCheck

[![Java tool contracts](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/test.yml/badge.svg)](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/test.yml)
[![Action smoke test](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/action.yml/badge.svg)](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/action.yml)
[![MIT](https://img.shields.io/badge/license-MIT-145c50)](LICENSE)
[Maven Central · 0.8.1](https://central.sonatype.com/artifact/io.github.algorithm-zh/toolcallcheck/0.8.1) · [简体中文](README.zh-CN.md) · [Releases](https://github.com/Algorithm-zh/ToolCallCheck/releases) · [Changelog](CHANGELOG.md)

**Test the Java arguments that Spring AI and LangChain4j tools actually receive.** Run locally in JUnit without a model, API key or running application.

Change an order ID from `long` to `double`. The same JSON passes validation and binds successfully, but `9007199254740993` arrives as `9007199254740992`.

[**Try three IDs in your browser**](https://algorithm-zh.github.io/ToolCallCheck/?en) · [Download the Maven starter](https://algorithm-zh.github.io/ToolCallCheck/toolcallcheck-starter.zip) · [Add to your project](#use-in-a-spring-ai-or-langchain4j-project) · [GitHub Action](docs/github-action.md)

[![Compare the Java long and double values for adjacent IDs](docs/quickstart.png)](https://algorithm-zh.github.io/ToolCallCheck/?en)

## Catch the change in JUnit

1. [Download the ZIP](https://algorithm-zh.github.io/ToolCallCheck/toolcallcheck-starter.zip), unzip it and run `mvn test` next to `pom.xml` with JDK 21 and Maven 3.9. The first run downloads dependencies from Maven Central.
2. Expect three passing tests. The third asserts that both frameworks bind two distinct IDs to the same `double`.
3. In [OrderIdTest.java](web/starter/src/test/java/example/OrderIdTest.java), change the first `track(long id)` to `track(double id)`. Run the tests again. The first test now fails on this assertion.

```java
ToolCallCheck.inspect(Orders.class, "track")
    .probe("{\"id\":9007199254740993}")
    .requireExactInteger("id");
```

The browser replays values recorded in CI. The local tests run the native binders and capture the arguments without executing the tool body. [Inspect all 48 baseline calls](https://algorithm-zh.github.io/ToolCallCheck/#diff) · [Explore the 19-repository audit](https://algorithm-zh.github.io/ToolCallCheck/#audit) · [Download the offline report](https://github.com/Algorithm-zh/ToolCallCheck/releases/latest/download/viewer.html)

<details>
<summary>More reproductions · Spring AI nested schemas, LangChain4j decimal precision and tool upgrades</summary>

**[Spring AI #7656](https://github.com/spring-projects/spring-ai/pull/7656)** · Add a second parameter and a valid `code` is rejected. Send `label` instead and the Java method receives a null code. [Replay the case](docs/spring-schema-replay.md) with `mvn -Dtest=SpringSchemaReplayTest test`.

**New in 0.8.1** · [LangChain4j #7612](https://github.com/langchain4j/langchain4j/issues/7612) shows two distinct decimal inputs reaching the same `BigDecimal`. [Run the regression](src/test/java/dev/toolcallcheck/DecimalBindingTest.java) with `mvn -Dtest=DecimalBindingTest test`.

**Interactive report** · Compare every baseline request with its candidate outcome. Open a local `diff.json` in the browser or download `viewer.html` from a completed comparison. No report upload is required. [How the viewer works](docs/report-viewer.md).

**Contract diff** · [Check tool compatibility on pull requests](docs/contract-diff.md). Both versions of the example pass all six omission checks. Replaying the old calls reveals five affected tools, including an ID that silently changes and a default that doubles.

| Old call | What changed | Result |
| --- | --- | --- |
| `lookup({"id":2147483648})` | Long → Integer | Binding fails |
| `search({"query":"sample"})` | Optional detail becomes required | Schema rejects the request |
| `page({})` | Default size changes from 10 to 20 | Both bind, but the values differ |

**Source audit** · [Explore 419 tool methods and 812 direct parameters](benchmark/README.md) from a 19-repository sample. Five descriptions looked optional. Two were confirmed, two referred to nested content and one remained ambiguous.

**GitHub Action** · [Add a GitHub Action](docs/github-action.md) to scan a Maven module without changing its POM. Get a job summary and replay JSON when a valid omission fails. Declare fields that must be optional to catch an overly strict schema. [MateClaw PR #710](https://github.com/mateaix/mateclaw/pull/710) applies this check's underlying idea to two media tools.

**Cross-framework replay** · Replay one call against Spring AI and LangChain4j. Both bind `9007199254740993` to the expected `long`. Add `.0` and both deliver `9007199254740992`. [See the six inputs and results](docs/framework-comparison.md).

**Upstream tests** · [Six upstream methods, 98 trials](docs/upstream-replay.md). Every method passed a top-level omission scan. Three accepted JSON integers that the Java binder could not represent. The replay includes both sides of each boundary.

[Download the separate six-case tutorial](https://github.com/Algorithm-zh/ToolCallCheck/releases/latest/download/toolcallcheck.html) and switch between the original signatures and their controls. The report contains six examples with fourteen recorded outcomes. Its labels are in Chinese.

</details>

## Run the examples

Use JDK 21 and Maven 3.9. The library targets Java 17. No LLM, API key or running application is required.

```sh
git clone https://github.com/Algorithm-zh/ToolCallCheck.git
cd ToolCallCheck
mvn clean verify
```

Open `target/toolcallcheck.html` in a browser. It is regenerated from [the demo tests](src/test/java/dev/toolcallcheck/DemoTest.java). Expected failures in the examples are asserted by those tests.

## Audit a source tree without building it

```sh
java src/main/java/dev/toolcallcheck/SourceAudit.java path/to/src/main/java target/audit.csv
```

Run from this checkout with JDK 21. The CSV points to candidate parameters by file and line. Review the wording before turning a finding into an [explicit omission test](docs/github-action.md). The [replay script](benchmark/replay.py) regenerates the public index from pinned Git objects.

## Use in a Spring AI or LangChain4j project

Add [ToolCallCheck 0.8.1](https://central.sonatype.com/artifact/io.github.algorithm-zh/toolcallcheck/0.8.1) from Maven Central as a test dependency. Keep your application's `spring-ai-model` or `dev.langchain4j:langchain4j` dependency and compile your tools with `-parameters`. Include both frameworks only for cross-framework comparisons.

```xml
<dependency>
  <groupId>io.github.algorithm-zh</groupId>
  <artifactId>toolcallcheck</artifactId>
  <version>0.8.1</version>
  <scope>test</scope>
</dependency>
```

[Verify signatures or install manually from GitHub](docs/central.md).

### Compare a tool before and after a migration

```java
var original = ToolCallCheck.inspect(Original.class, "orders");
var migrated = ToolCallCheck.inspect(Migrated.class, "orders");
original.compareWith(migrated, "{\"id\":7,\"limit\":5}").requireSameArguments();
migrated.probe("{\"id\":9007199254740993}").requireExactInteger("id");
```

See the [runnable example](src/test/java/dev/toolcallcheck/MigrationTest.java). A matching result only tells you the two methods received equivalent values. The second assertion checks the original JSON integer against the captured argument.

### Scan a class with no handwritten JSON

```java
@Test
void checkAllOrdersTools() {
    ToolCallCheck.scan(Orders.class).verify();
}
```

For every declared `@Tool` method the scanner generates a baseline, checks it with the actual schema and binder, then drops one supplied field at a time. The class below contains a deliberately broken tool. Both this scan and the explicit check below should catch it.

To inspect results before failing CI, save the report first.

```java
var report = ToolCallCheck.scan(Orders.class);
java.nio.file.Files.writeString(java.nio.file.Path.of("scan.json"), report.toJson());
report.verify();
```

The report preserves the original requests and a smaller replay input for each failing omission when possible. For example, the [sample scan](https://github.com/Algorithm-zh/ToolCallCheck/releases/download/v0.2.0/toolcallcheck-scan.json) contains two independent failures. The scanner removed an unrelated note and retained the sibling flag, since removing both flags would hide which one triggered the failure.

| Outcome | Interpretation |
| --- | --- |
| PASSED | The baseline bound, and every schema-accepted single omission bound. Required fields may be rejected normally. |
| FAILED | An accepted omission failed binding (see `failures`), or two parameters share a name (see `detail`). |
| SKIPPED | The signature was unsupported or no usable baseline could be generated. Supply a domain-specific example to `inspect(...).verify(...)` when applicable. |

Strict verification fails on FAILED and SKIPPED. Scanning a class with no declared tools throws. Example generation covers common scalars, enums, objects and arrays up to 12 levels deep. It does not solve arbitrary constraints or expand recursive references. Reduction tries up to 32 other fields per failure. It accepts a smaller input only if the same diagnostic recurs and restoring the target field makes binding succeed. The result is not guaranteed to be globally minimal.

### Catch duplicate LangChain4j parameter names

On `main`, the scanner detects [LangChain4j #7644](https://github.com/langchain4j/langchain4j/issues/7644) before generating a request. For example, `plan(@P(name = "to") String from, String to)` exposes one JSON key for both the origin and destination. A call with `{"to":"Paris"}` can populate both arguments with Paris. Remove the alias to expose `from` and `to` separately.

`inspect` throws for this declaration. A class scan reports `FAILED` with both Java names, continues scanning sibling methods and blocks baseline capture. Run [the regression tests](src/test/java/dev/toolcallcheck/LangChainTest.java) with `mvn -Dtest=LangChainTest test`. This check is not included in v0.8.1.

### Explore nested inputs and numeric boundaries

```java
var check = ToolCallCheck.inspect(Orders.class, "find");
var report = check.explore(); // Or supply JSON and a limit via explore(seed, 128).
java.nio.file.Files.writeString(java.nio.file.Path.of("replay.json"), report.toJson());
report.verify();
```

This opt-in check traverses a concrete request, including objects inside arrays. It tries null, empty arrays, single omissions, and pairs of sibling fields that each bound successfully when omitted alone. It also probes adjacent integers at both signs of the Java int and long limits and the float and double precision transitions. The original `scan()` remains a top-level omission check.

Each trial records JSON Pointer paths, literal request strings, validation and binding outcomes. A numeric trial contains two requests. The default limit is 128 trials per method. A missing or unbindable baseline raises an exception. `verify()` fails on binding errors or a truncated run. Review `collisions()` separately, since some applications intentionally round numbers. See [nested and numeric tests](src/test/java/dev/toolcallcheck/ExplorationTest.java).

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
| `compareWith(other, json)` | Replay one call. Report changed status, changed arguments, equal arguments or an incomparable result. |
| `probe(json).requireExactInteger(field)` | Check a top-level numeric argument against the exact mathematical integer in the request. |
| `probe(json)` | Validate one request, then capture the bound arguments or a diagnostic. |
| `omissions(seed)` | Drop each supplied top-level field once and return the observations by field. |
| `verify(seed, fields...)` | Require schema-valid omissions to bind. Named fields must also be optional, even when the schema says otherwise. |
| `distinguish(a, b)` | Compare bound values. If either request fails, return UNCOMPARABLE. |
| `allowExplicitNull(field)` | Return a modified test contract allowing explicit null, independently of whether the key is required. |

The library reads the framework's tool definition, validates JSON with networknt, then passes accepted inputs through Spring AI's `MethodToolCallback` or LangChain4j's `DefaultToolExecutor`. Mockito records the typed arguments at the receiver. The tool body is skipped. No provider-specific schema rewriting, result conversion or business behavior is tested.

Use trusted local classes and synthetic inputs. Class initialization and DTO deserializers can still run. Diagnostics can contain supplied data. Methods must be declared directly, public, overridable, uniquely named and annotated with `@Tool`. Comparisons use `Objects.deepEquals` on individual arguments, so DTOs need value equality. The scanner excludes `ToolContext`, `@ToolMemoryId`, `InvocationContext`, `InvocationParameters` and `LangChain4jManaged`. Use the Java method name for discovery. LangChain4j arguments use the exposed `@P` name when set.

## Evidence and scope

- [Spring AI #6723](https://github.com/spring-projects/spring-ai/issues/6723) inspired the primitive regression test. A direct framework call reproduces the failure independently of this library.
- [Spring AI #6046](https://github.com/spring-projects/spring-ai/issues/6046) motivated the missing-versus-null example. The default schema rejects null. A deliberately relaxed contract exposes the collision.
- [Upstream replay](docs/upstream-replay.md) compiles pinned Spring AI, Alibaba and community examples after checking their SHA-256. A separate [Microsoft integration test](src/test/java/dev/toolcallcheck/TravelToolsIT.java) checks Chinese input strings. The music and 3D demo uses reconstructed signatures. [Separate MateClaw checks](docs/mateclaw.md) use the upstream tool classes.

CI checks Spring AI 1.1.5, 2.0.0 and 2.1.0 with LangChain4j 1.18.0, plus a [standalone consumer](integration/standalone/pom.xml) for each framework. To run one version locally, use `mvn "-Dspring-ai.version=2.0.0" clean verify`.

## License

[MIT](LICENSE)
