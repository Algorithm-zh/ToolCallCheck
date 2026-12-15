# When a schema-valid integer cannot reach Java

**One request changes by one unit.** In Spring AI's [MathTools.java](https://github.com/spring-projects/spring-ai-examples/blob/1363e0bd0c4f5dbf3cc017e4a0ed699a300be2cd/model-context-protocol/dynamic-tool-update/server/src/main/java/org/springframework/ai/mcp/sample/server/MathTools.java), the generated schema for `sumNumbers` describes two integers. It has no upper bound on either parameter. The Java signature uses `int`.

| Request | Schema | Java binding |
| --- | --- | --- |
| `{"number1":2147483647,"number2":1}` | Accepted | Bound |
| `{"number1":2147483648,"number2":1}` | Accepted | Failed, outside the range of int |

The harness stops at the method boundary. It does not perform the addition. An application requiring 32-bit inputs can declare and enforce the range from −2,147,483,648 to 2,147,483,647 and test both ends of it.

## Sample and results

We compiled three unmodified source files separately on JDK 21 and used a mock receiver. All six methods passed the original single-field omission scan. The table shows the additional trials from `explore()` for **one** version. Spring AI 1.1.5, 2.0.0 and 2.1.0 produced the same counts locally.

| Java method | Trials | Requests | Schema rejected | Binding failed | Equal numeric pairs |
| --- | ---: | ---: | ---: | ---: | ---: |
| MathTools.sumNumbers | 20 | 36 | 4 | 20 | 0 |
| MathTools.multiplyNumbers | 20 | 36 | 4 | 20 | 0 |
| MathTools.divideNumbers | 20 | 36 | 4 | 0 | 8 |
| CalendarStubTools.createCalendarEvent | 12 | 12 | 10 | 0 | 0 |
| CalendarStubTools.getAvailableTimeSlots | 16 | 24 | 7 | 10 | 0 |
| TodoWriteTool.todoWrite | 10 | 10 | 9 | 0 | 0 |
| **Total** | **98** | **154** | **38** | **50** | **8** |

The remaining 66 requests reached the receiver. One numeric trial compares two requests. Counts exclude baseline and repeat checks. The 50 binding failures come from the same integer range mismatch on three methods. Eight pairs reached identical Java arguments on the method accepting doubles. Approximation may be intentional. Each pair needs a domain-specific decision.

**Scope.** These are controlled boundary inputs to example classes. Results cannot estimate production failure rates. The test never calls a model or service. It does not evaluate whether a calendar duration is sensible, whether dates are correctly formatted, or whether a task list satisfies business rules.

## Inspect or reproduce

- [MathTools.java](https://github.com/spring-projects/spring-ai-examples/blob/1363e0bd0c4f5dbf3cc017e4a0ed699a300be2cd/model-context-protocol/dynamic-tool-update/server/src/main/java/org/springframework/ai/mcp/sample/server/MathTools.java) supplies two int methods and one double method.
- [CalendarStubTools.java](https://github.com/alibaba/spring-ai-alibaba/blob/191a61910d444ede4f3a5fbd7e4e077068a51279/examples/multiagent-patterns/supervisor/src/main/java/com/alibaba/cloud/ai/examples/multiagents/supervisor/tools/CalendarStubTools.java) supplies the calendar methods and a list of attendees.
- [TodoWriteTool.java](https://github.com/spring-ai-community/spring-ai-agent-utils/blob/3c9d5dc2349af94de9fa5e14d312aa7308eadd35/spring-ai-agent-utils/src/main/java/org/springaicommunity/agent/tools/TodoWriteTool.java) accepts a list of records. Look for `/todos/0/content` in the JSON.
- [Spring AI 2.1.0 report](https://github.com/Algorithm-zh/ToolCallCheck/releases/download/v0.3.0/upstream-exploration.json) includes full input schemas and raw numeric literals encoded as JSON strings.

The [manifest](../src/test/resources/upstream.txt) pins each source URL and SHA-256. The [integration test](../src/test/java/dev/toolcallcheck/UpstreamExamplesIT.java) checks the source bytes before compilation and replays binding failures. A fourth source is used by the separate Microsoft test and excluded from the table.

Run this from the repository root in Bash with JDK 21, Maven, curl and sha256sum. [PowerShell instructions](../README.zh-CN.md#复跑独立源码验证) are also available.

```bash
set -euo pipefail
mkdir -p .local
while read -r hash url; do
  file=".local/${url##*/}"
  curl --fail --location --retry 3 "$url" -o "$file"
  echo "$hash  $file" | sha256sum --check
done < src/test/resources/upstream.txt
mvn '-Dtest=*Test,*IT' clean verify
```

Read `target/upstream-exploration.json`. For a different version, add `-Dspring-ai.version=1.1.5` or `-Dspring-ai.version=2.0.0` to the Maven command. To change the application-specific input, pass a complete schema-valid and bindable JSON string to `explore(seed)`.
