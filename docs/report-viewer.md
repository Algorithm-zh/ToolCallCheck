# Read a contract comparison

[Open the demo](https://algorithm-zh.github.io/ToolCallCheck/#diff) · [Open the source audit](https://algorithm-zh.github.io/ToolCallCheck/#audit) · [Generate a report in CI](contract-diff.md)

![The two bound values in the contract comparison](preview.png)

The demo compares two intentionally different versions of `example.Orders`. Open **track** and compare the last digit of the ID in the two panels. The JSON contains `9007199254740993`. The baseline keeps the integer. The candidate's `double` receives `9007199254740992`. The browser displays scalar text captured by Java.

1. Pick a tool. Changed calls appear first. The arrows move between requests for that tool. Each segment in the overview selects a baseline request for reports with up to 96 samples. Larger reports display aggregate proportions.
2. Copy the original input or expand the signatures, schemas and raw diagnostic. A removed tool has no candidate invocation. The example shows 48 baseline samples and 47 replays.
3. Open **Source audit** for the separate [pinned sample](../benchmark/README.md). Search for a repository, rank it by methods or parameters, or follow a field to its source. The audit always describes that fixed sample, even after a local comparison is imported.

## Your own reports

Use **Open report** with a ToolCallCheck 0.8 `diff.json` up to 16 MB and 2,000 tools. Earlier comparisons lack the two-sided traces. The viewer retains the current report if an import fails. **Reset** restores the embedded report. **Export JSON** downloads the active comparison.

The viewer works offline with no remote dependencies. It does not upload imported files. Its source links open external sites only on request. The HTML embeds the full comparison, which can include schema descriptions, generated example values and diagnostics. Review these before sharing any artifact. The GitHub Action builds the viewer only after a completed comparison. It never deploys the consumer's site.

## Build and test locally

Use Python 3.9+ with any v0.8 comparison. The packager uses only the standard library.

```sh
python web/build.py diff.json target/viewer.html
```

To check the demo, download the [example diff](https://github.com/Algorithm-zh/ToolCallCheck/releases/download/v0.8.0/diff.json) and run the following commands with Chrome and Python Playwright installed.

```sh
python web/build.py diff.json target/viewer.html --demo
python web/smoke.py
```

The smoke test expects the six synthetic tools in this repository. It checks both languages, four viewport sizes, all baseline inputs, source filtering, import errors, text escaping and a JSON export round trip.

The [start page](https://algorithm-zh.github.io/ToolCallCheck/) replays three recorded calls from the public fixture. It displays captured strings and computes the difference with `BigInt`. Run the downloaded project to exercise the actual Java binders. The browser does not run Java.

Use `--demo` only with the public fixture. It adds the start page and embeds the [starter project](../web/starter). It never anonymizes data. The Pages build uses `--site` to also write a downloadable ZIP and social preview next to the HTML. Without either flag the standalone report opens directly on the supplied comparison.
