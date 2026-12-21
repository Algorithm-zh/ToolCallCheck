# Changelog

Versions follow Semantic Versioning. Before 1.0, minor releases may change the public API.

## Unreleased

- [Replay three order IDs](https://algorithm-zh.github.io/ToolCallCheck/) and download a standalone JUnit project using ToolCallCheck 0.8.1 from Maven Central.

- Detect [duplicate LangChain4j parameter names](https://github.com/langchain4j/langchain4j/issues/7644) before schema generation. Report the affected method without losing sibling results or writing an incomplete baseline.
- Exclude framework-managed LangChain4j arguments from name checks and recorded values.

## 0.8.1 · 2026-12-16

- Add a [raw executor comparison](src/test/java/dev/toolcallcheck/DecimalBindingTest.java) for two different decimals that reach a LangChain4j 1.18.0 tool as the same BigDecimal. Reported in [#7612](https://github.com/langchain4j/langchain4j/issues/7612).
- Ship signed binaries, sources, Javadoc and the POM together in a [verifiable Central bundle](docs/central.md). GitHub releases and Maven Central publication are separate steps.

## 0.8.0 · 2026-12-16

- Explore [the public demo](https://algorithm-zh.github.io/ToolCallCheck/) and the pinned source audit in Chinese or English. The browser reads local v0.8 comparison files without uploading them.
- Add `traces` to `diff.json`, including signatures, schemas and scalar arguments for previously bound requests. Large numbers retain their exact text. The existing `replayed` and `changes` fields remain available.
- Include a standalone HTML report in the two-module Action artifact. Comparison mode now requires Python 3.9+. The public deployment uses only the example modules in this repository.

## 0.7.0 · 2026-12-16

- Capture previously bound synthetic requests and replay them on a different classpath with `ContractDiff`. Compare top-level scalar values, schema rejection, binding failure and removed tools.
- Add `base-directory` to the [GitHub Action](docs/contract-diff.md). The gate writes a baseline, comparison and job summary before reporting regressions.
- Add an [upgrade fixture](integration/diff) with five deliberately changed tools and a compatible widening control. Both versions pass the standalone omission scan.

## 0.6.0 · 2026-12-16

- Add a JDK-only syntax-tree scanner for Spring AI and LangChain4j tool parameters. It can run without a target build or application classpath.
- Publish a [pinned source audit](benchmark/README.md) covering 419 methods and 812 parameters. The replay checks both generated CSV files byte for byte.
- Compile six unmodified LangChain4j files in the manual integration suite. Check both sides of the signed integer limits and export the exploration report.

## 0.5.0 · 2026-12-15

- Add a [composite GitHub Action](docs/github-action.md) for a single Maven module. ASM discovers annotated methods in compiled classes. The action runs top-level omission checks and publishes a job summary and JSON artifact before enforcing results.
- Support explicit optional field declarations. Unknown declarations, skipped tools and empty discovery fail the check.
- Add a [consumer fixture](integration/action) without a ToolCallCheck dependency and a workflow that checks passing and failing calls on Ubuntu.

## 0.4.0 · 2026-12-15

- Run the same checks on LangChain4j 1.18.0 and Spring AI. Both framework dependencies are now optional. Applications that previously relied on transitive Spring AI must declare it directly.
- Replay the same JSON with `compareWith` and check top-level numeric fidelity with `requireExactInteger`. [Six replay cases](docs/framework-comparison.md) include a shared precision loss.
- Display both frameworks' results in the offline report. Format Java arguments before sending them to the browser so large integers remain exact.
- Test each framework in a separate consumer and document two [MateClaw schema checks](docs/mateclaw.md).

## 0.3.0 · 2026-12-15

- Opt into nested field exploration, sibling omission pairs, explicit nulls, empty arrays and adjacent integer controls with `inspect(...).explore()`.
- Export the tested schema, JSON Pointer paths, replay inputs, diagnostics and numeric collisions. Incomplete runs cannot pass strict verification.
- Replay six methods from three pinned upstream source files. See [observations and limitations](docs/upstream-replay.md). A manual Actions run includes these and the Microsoft integration check.

## 0.2.0 · 2026-12-15

- Scan all declared tools in a class with `ToolCallCheck.scan(Orders.class).verify()`.
- Build a deterministic example from common Spring AI schema shapes. Report unsupported methods and unusable baselines as skipped. Strict verification fails on incomplete coverage.
- Preserve original requests and reduce binding failures by removing unrelated fields. Check the same error recurs and restoring the target parameter succeeds.
- Export results as JSON via `ScanReport.toJson()`. CI now archives the HTML demo and a sample scan.

## 0.1.0 · 2026-12-15

- Inspect Spring AI tool definitions and record typed Java arguments without running the tool body.
- Check single-field omissions, compare two distinct requests and test explicit nullability overrides.
- Replay five scenarios in a standalone HTML report.
- Test against Spring AI 1.1.5, 2.0.0 and 2.1.0 on JDK 21.
