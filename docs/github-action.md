# Check Java tools on a pull request

Add this file as `.github/workflows/tool-contracts.yml`. The project needs a Maven module with production `@Tool` methods. The Action builds its own scanner from the selected Git ref. The example application has [no ToolCallCheck dependency](../integration/action/pom.xml).

```yaml
name: Check tool contracts
on: [push, pull_request]
permissions:
  contents: read
jobs:
  tools:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: '21'
          cache: maven
      - uses: Algorithm-zh/ToolCallCheck@v0.8.1
        id: tools
```

To compare two revisions, follow the [two-checkout pull request example](contract-diff.md). Set `base-directory` to enable replay. A completed comparison adds `baseline.json`, `diff.json` and a standalone [viewer.html](report-viewer.md) to the artifact and exposes `regressions`, `diff` and `viewer` as step outputs. Comparison mode uses Python 3.9+ to bundle the HTML.

## Protect an explicit promise

An omission scan tests every generated top-level field. If a schema says lyrics are mandatory, a rejected omission would normally be expected. Declare a business expectation to turn that rejection into a failure. This is the distinction behind the [MateClaw example](mateclaw.md).

For the [example module](../integration/action), replace the final step above with the following step. Adjust names to match your application.

```yaml
      - uses: Algorithm-zh/ToolCallCheck@v0.8.1
        id: tools
        with:
          working-directory: integration/action
          package: demo.broken
          expect-optional: |
            demo.broken.Media#play.lyrics
          artifact-name: media-contracts
```

The [example workflow](../.github/workflows/action.yml) deliberately checks a failing module and verifies the JSON before it can pass.

| Tool | Result | Omitted field | Replay JSON |
| --- | --- | --- | --- |
| `demo.broken.Media#find` | BINDING_FAILED | `detail` | `{"id":"sample"}` |
| `demo.broken.Media#play` | SCHEMA_REJECTED | `lyrics` | `{"prompt":"sample"}` |

For the first case, use `Boolean` and decide how your application treats an absent value. For the second, mark the field `@ToolParam(required = false)` if clients should be able to omit it.

## Configuration

| Input | Default | Meaning |
| --- | --- | --- |
| `working-directory` | `.` | One independently buildable Maven module, relative to the checkout. |
| `base-directory` | empty | Separate Maven module used to capture the previous contract. Leave empty to run only the omission scan. |
| `package` | all | Exact package plus subpackages. |
| `expect-optional` | empty | One `fully.qualified.Class#javaMethod.field` per line. Use the binary name with `$` for nested classes and the exposed JSON name for fields. |
| `artifact-name` | `toolcallcheck` | Choose distinct names for multiple calls in one run. |

The step returns `passed`, `failed`, `skipped` and `errors` as counts and `report` as a runner-local path. The artifact contains `summary.md` and `report.json`. The summary prioritizes findings and displays at most 60 methods and 20 discovery errors. The JSON includes every result and the input for each failed omission.

The check fails when any tool fails, any method is skipped, no tools are scanned or an expected field cannot be matched. A compilation or dependency failure stops the job before a report is available. A failed omission or declaration still produces an artifact before the check fails.

## Runtime and limits

- Tested on Ubuntu with Bash, JDK 21 and Maven 3.9. The Action runs `clean compile` on the selected module with `-Dmaven.compiler.parameters=true`, then scans `target/classes`. A module that disables parameter names explicitly may need a compiler configuration change.
- ASM reads method annotations before the scanner loads candidate classes. The runner uses the application's framework jars and puts its own validation and mocking dependencies first. A conflicting library version can affect binding. Confirm important findings in the application's JUnit classpath.
- The default mode checks directly declared Spring AI and LangChain4j methods and single top-level omissions. It does not infer optionality from prose. Comparison mode also explores numeric boundaries on the baseline. Use the JUnit API for custom inputs and nested checks.
- Run with read-only permissions on disposable runners. Maven build logic, class initializers and DTO deserializers can execute project code. Reports may contain values from project schemas and diagnostics. Use synthetic examples and review artifact access.
