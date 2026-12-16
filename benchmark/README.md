# What does “optional” refer to?

We parsed 282 Java files from a fixed sample of 19 public repositories. Fifteen contained recognized tool methods. Five parameter descriptions warranted review. Two describe an optional argument that the generated schema requires. Two refer to something inside a required argument. One leaves the meaning of “blank” open.

[Per-repository counts](coverage.csv) · [Parameter index with source links](parameters.csv) · [Pinned commits](repos.txt) · [Reproduction workflow](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/benchmark.yml)

| Framework | Tool declarations | Direct parameters | Explicit required=false¹ | int or Integer |
| --- | ---: | ---: | ---: | ---: |
| Spring AI | 294 | 673 | 252 | 72 |
| LangChain4j | 125 | 139 | 1 | 19 |
| Total | 419 | 812 | 253 | 91 |

¹ Counts rows classified as `false`. Nullable annotations, optional wrappers and explicit defaults have separate categories. The 91 integer declarations are possible inputs for boundary checks. A Java type alone cannot establish a binding failure.

## Review log

All five candidates occur in the same pinned MateClaw revision. Each link points to the parameter declaration. The scanner reports all five, including the false positives.

| Field | Review | Reason |
| --- | --- | --- |
| [music_generate.lyrics](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/music/MusicGenerateTool.java#L27) | Reproduced | Omitting lyrics fails schema validation even for instrumental music. |
| [model3d_generate.imageUrl](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/model3d/Model3dGenerateTool.java#L30) | Reproduced | The generated schema requires a reference image even for a text prompt. |
| [delegateParallel.tasksJson](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/builtin/DelegateAgentTool.java#L459) | False positive | The sample payload contains a nested key named optional. |
| [renderPdf.markdown](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/builtin/PdfRenderTool.java#L81) | False positive | The document can omit its YAML front matter. The document itself is required. |
| [model3d_generate.model](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/model3d/Model3dGenerateTool.java#L31) | Ambiguous | An empty string may select the default. The description does not settle whether a missing key is allowed. |

The first two cases have [separate before/after tests](../docs/mateclaw.md) and [upstream PR #710](https://github.com/mateaix/mateclaw/pull/710). The source scanner cannot establish a runtime mismatch on its own.

## Run it

From the repository root with JDK 21, Python 3.9+ and Git, run the following command. The first run fetches the pinned revisions into bare repositories under `.local/benchmark`. It can download substantial history snapshots. The script reads Git objects without checking out or running upstream code.

```sh
python benchmark/replay.py --check
```

This rebuilds both CSV files in `target/benchmark` and checks byte equality. Use `--cache PATH` to supply an existing collection of clones. The script looks for `PATH/owner/repo` or `PATH/repo` and verifies the commit is available. For a single Java source directory, use this command without Python, Maven or Git.

```sh
java src/main/java/dev/toolcallcheck/SourceAudit.java path/to/src/main/java target/audit.csv
```

A local scan reports file paths and line numbers. The benchmark replaces those with GitHub permalinks and SHA-256 digests of original Git blobs. Blank parameter cells represent methods with no visible inputs. Parameter names are Java identifiers, so check aliases before using a field in an Action rule.

## How to read the counts

- This convenience sample includes frameworks, applications, tutorials and test fixtures. Production source trees in example and integration-test modules count. Forks and similar implementations are not deduplicated. MateClaw alone contributes 418 of 812 parameters. These totals cannot estimate a population defect rate.
- The replay considers Java files under `src/main/java`, excludes paths under `resources`, and filters for likely `@Tool` annotations before parsing. The JDK compiler parses syntax trees with annotation processing disabled. Parse errors stop the run.
- The parser matches Spring AI or LangChain4j by qualified name or imports and indexes direct method parameters. It skips recognized injected contexts and memory IDs. It does not resolve the project classpath, expand composed annotations, follow method bodies or inspect DTO fields. Ambiguous imports, aliases, unusual annotation formatting and constants may need manual review.
- A method is counted by source path, declaring class, method name and declaration line. Same-line overloads can coincide. One row per visible parameter is retained. `presence` records syntactic evidence such as `implicit` or `unknown`, without assuming the runtime schema.
- `OPTIONAL_TEXT` marks literal descriptions containing the word “optional” or 可选, 非必填, 可留空, 可以省略 or 可省略 where required is implicit or true. `OPTIONAL_PRIMITIVE` marks a primitive with a false or nullable marker and no declared default. There were no matches for the latter rule. Unflagged parameters were not individually reviewed.

## Separate runtime check

The [LangChain4j integration test](../src/test/java/dev/toolcallcheck/LangChainExamplesIT.java) compiles six pinned upstream files unchanged. Four example tools passed the basic omission scan. The [booking](https://github.com/langchain4j/langchain4j/blob/f73fb3d603d8e01fa10131195a2708c80f67d794/integration-tests/integration-tests-test-assertions/src/main/java/com/example/support/BookingTools.java) and [refund](https://github.com/langchain4j/langchain4j/blob/f73fb3d603d8e01fa10131195a2708c80f67d794/integration-tests/integration-tests-test-assertions/integration-tests-test-assertions-spring/src/main/java/com/example/support/refund/RefundTools.java) examples each have an `int` input. With LangChain4j 1.18.0, both bind the two signed 32-bit limits exactly. Both generated schemas admit values one unit beyond either limit, where the executor rejects them.

The full exploration records 28 trials and 44 requests, excluding baselines and repeated assertions. Twenty requests hit the same range mismatch across two methods. No booking or refund service ran. [Download the runtime evidence](https://github.com/Algorithm-zh/ToolCallCheck/releases/download/v0.6.0/langchain4j-exploration.json) or follow the [pinned integration instructions](../README.zh-CN.md#复跑独立源码验证).
