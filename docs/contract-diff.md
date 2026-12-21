# Would yesterday's tool calls still work?

Both [the old module](../integration/diff/base/src/main/java/example/Orders.java) and [the new module](../integration/diff/head/src/main/java/example/Orders.java) pass all six single-field omission checks. Comparing them catches five changes. The modules use the same Java class name, different Spring AI versions and LangChain4j 1.18.0. The changes are intentional examples.

| Exposed tool | One input accepted before | Result after the change |
| --- | --- | --- |
| `lookup` | `{"id":2147483648}` | The schema accepts the value, but the new `Integer` parameter cannot receive it. |
| `search` | `{"query":"sample"}` | Omitting `detail` now fails schema validation. |
| `page` | `{}` | Both versions bind successfully. The default page size changes from 10 to 20. |
| `track` | `{"id":9007199254740993}` | The new `double` receives 9007199254740992. |
| `ping` | `{}` | No tool with this exposed name remains. |
| `count` | `{"limit":2147483647}` | All tested old calls still work after widening the integer and adding an optional field. |

The baseline contains 48 distinct tool/input pairs. The candidate replays 47 of them. The removed tool accounts for the remaining pair. [Download the comparison](https://github.com/Algorithm-zh/ToolCallCheck/releases/download/v0.8.1/diff.json) and [the baseline](https://github.com/Algorithm-zh/ToolCallCheck/releases/download/v0.8.1/baseline.json). Each failing input is a JSON string so ordinary JSON readers can display it without rounding its numbers.

## Inspect the result

[Open the example](https://algorithm-zh.github.io/ToolCallCheck/#diff) or download `viewer.html` from a completed comparison. Since 0.8 the `traces` field in `diff.json` records both contracts and every baseline sample, including unchanged calls. Numbers in the scalar maps are strings to avoid browser rounding. [Viewer guide](report-viewer.md).

## Run on a pull request

Save as `.github/workflows/tool-compatibility.yml`. This example checks the pull request's proposed merge against its base commit. Both checkouts must contain an independently buildable Maven module. Append the same module path to `before` and `after` if needed.

```yaml
name: Tool compatibility
on: [pull_request]
permissions:
  contents: read
jobs:
  replay:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
        with:
          ref: ${{ github.event.pull_request.base.sha }}
          path: before
          persist-credentials: false
      - uses: actions/checkout@v7
        with:
          path: after
          persist-credentials: false
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: '21'
          cache: maven
      - uses: Algorithm-zh/ToolCallCheck@v0.8.1
        with:
          base-directory: before
          working-directory: after
```

Run this on disposable runners with read-only permissions. Both builds run Maven project code. The tool bodies are mocked, but classes and DTO deserializers can still execute code. Baselines include schemas, generated inputs and captured scalar values. Review them for sensitive examples before sharing.

The [smoke test](../.github/workflows/action.yml) uses two local fixture directories to exercise the same comparison. It expects the Action to fail and checks the uploaded evidence. Avoid copying its `continue-on-error` setting into your enforcement workflow.

## Use from Java

```java
var oldTool = ToolCallCheck.inspect(OldOrders.class, "find");
var newTool = ToolCallCheck.inspect(NewOrders.class, "lookupById");
var file = Path.of("baseline.json");
ContractDiff.capture(oldTool).write(file);
var result = ContractDiff.read(file).compare(newTool);
result.write(Path.of("diff.json"));
result.verify();
```

Use the same exposed name on each method, such as `@Tool(name = "lookup")`. The snapshot can cross JVMs. Call `capture` on the old classpath and `read(...).compare(...)` on the new one. See [tests](../src/test/java/dev/toolcallcheck/ContractDiffTest.java).

## How to interpret a result

1. Generate a seed from the old schema. Explore omissions, nulls, empty arrays and adjacent numeric boundaries. Deduplicate by input string. Only inputs that actually bind on the baseline are retained.
2. Match methods by the exposed tool name. New names are allowed. A missing name produces `TOOL_REMOVED`. A Java rename with a stable exposed name keeps the match. Duplicate names fail the comparison. Restrict the package when different agents intentionally reuse names.
3. Apply the candidate schema and binder to each retained request. Fail on `SCHEMA_REJECTED` or `BINDING_FAILED`. Compare old top-level scalar arguments by field name and value, including null, booleans, strings, enum names and exact numeric values. A changed or missing scalar produces `VALUE_CHANGED`. New fields are ignored for value comparison.
4. The Action also enforces the ordinary omission scan and any `expect-optional` declarations on the candidate. Unusable baselines, skipped tools and truncated exploration fail the gate. The budget is 128 trials per baseline tool. One numeric trial can produce two requests.

The job summary shows one example per affected tool and change category, up to 40 rows. The `regressions` output counts distinct affected tools. `replayed` counts actual candidate calls. A removed tool contributes a finding without a replay. `report.json` contains the omission scan, and `diff.json` contains the comparison.

This is bounded compatibility evidence. Changes to descriptions, return values, nested DTO values, model behavior and business logic are outside this comparison. A clean report only covers the tested inputs. Both tool code and dependency versions may affect results. Isolate one change at a time when investigating the cause.
