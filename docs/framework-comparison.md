# Replaying an orders tool across Java frameworks

The [test](../src/test/java/dev/toolcallcheck/MigrationTest.java) passes the same raw JSON to two tools with a required `long id` and an optional `Integer limit`. The migrated tool declares `@P(defaultValue = "10", required = false)`. This is a deliberate application choice. Both receivers are Mockito mocks.

Run `mvn -Dtest=MigrationTest test` with JDK 21. Open `target/framework-comparison.json` for the generated schemas, original inputs, typed arguments and verdicts. Use an exact-number JSON reader to inspect large IDs.

| Input | Spring AI 2.1.0 | LangChain4j 1.18.0 | Verdict |
| --- | --- | --- | --- |
| `{"id":7,"limit":5}` | 7, 5 | 7, 5 | SAME_ARGUMENTS |
| `{"id":7}` | 7, null | 7, 10 | ARGUMENTS_CHANGED |
| `{"id":7,"limit":5,"extra":1}` | Schema rejected | 7, 5 | STATUS_CHANGED |
| `{"id":9007199254740993.0,"limit":5}` | 9007199254740992, 5 | 9007199254740992, 5 | SAME_ARGUMENTS |
| `{}` | Schema rejected | Schema rejected | UNCOMPARABLE |
| `{"id":9007199254740993,"limit":5}` | 9007199254740993, 5 | 9007199254740993, 5 | SAME_ARGUMENTS |

Spring AI's generated schema sets `additionalProperties` to false here. The LangChain4j specification leaves the keyword unset. ToolCallCheck validates both schemas with networknt before invoking either binder. A rejection in this table says nothing about how a direct call without validation would behave.

## When agreement hides a problem

Compare rows four and six. The exact decimal value is an integer in both rows. Both validators accept the requests. In the fourth row, each receiver gets an ID one below the supplied value. The offline demo includes two adjacent IDs and a control using integer literals.

```java
var tool = ToolCallCheck.inspect(Migrated.class, "orders");
tool.probe("{\"id\":9007199254740993,\"limit\":5}").requireExactInteger("id");   // passes
tool.probe("{\"id\":9007199254740993.0,\"limit\":5}").requireExactInteger("id"); // fails
```

For identifiers, a string contract can preserve the spelling as well as the value. The check above covers a top-level numeric argument. It makes no assertion about nested DTOs, a model provider's schema rewriting or the service behind a tool.

## Reproduce single-framework use

Run the following commands from the repository root. Each profile loads the installed library and only one framework.

```sh
mvn install
mvn -f integration/standalone/pom.xml -Pspring clean test
mvn -f integration/standalone/pom.xml -Plangchain4j clean test
```
