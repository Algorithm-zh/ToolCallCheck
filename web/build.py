"""Bundle one comparison and the public benchmark into a standalone HTML file."""
import base64
import csv
import io
import json
import sys
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
BENCH = HERE.parent / "benchmark"


def rows(file):
    with (BENCH / file).open(encoding="utf8", newline="") as stream:
        return list(csv.DictReader(stream))


def starter():
    """Only include the runnable example, never local build outputs or IDE files."""
    buf = io.BytesIO()
    files = ["pom.xml", "README.md", "src/test/java/example/OrderIdTest.java",
             "src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker"]
    with zipfile.ZipFile(buf, "w") as archive:
        for name in files + ["LICENSE"]:
            path = (HERE.parent if name == "LICENSE" else HERE / "starter") / name
            archive.writestr(zipfile.ZipInfo(name), path.read_text(encoding="utf8").encode("utf8"),
                             compress_type=zipfile.ZIP_DEFLATED)
    return buf.getvalue()


def build(source, target, demo, site=False):
    demo = demo or site
    report = json.loads(source.read_text(encoding="utf8"))
    if not report.get("traces"):
        raise ValueError("Expected a ToolCallCheck 0.8+ diff.json with traces")
    audit = rows("coverage.csv")
    pins = dict(line.split() for line in (BENCH / "repos.txt").read_text(encoding="utf8").splitlines())
    for row in audit:
        row["commit"] = pins[row["repository"]]
    flags = [{k: r[k] for k in ("repository", "parameter", "method", "source")}
             for r in rows("parameters.csv") if r["finding"]]
    payload = dict(report=report, demo=demo, audit=audit, flags=flags)
    if demo:
        archive = starter()
        payload["starter"] = base64.b64encode(archive).decode("ascii")
    data = json.dumps(payload, ensure_ascii=True,
                      separators=(",", ":")).replace("<", "\\u003c")
    html = (HERE / "index.html").read_text(encoding="utf8")
    if demo:
        html = html.replace("<!-- PREVIEW -->", """
<meta property="og:title" content="ToolCallCheck · Test what your Java tools receive">
<meta property="og:description" content="Replay a one-digit change in an order ID. Download the Spring AI and LangChain4j JUnit example.">
<meta property="og:image" content="https://algorithm-zh.github.io/ToolCallCheck/quickstart.png">
<meta name="twitter:card" content="summary_large_image">""")
    for mark, file, extra in [("/* STYLE */", "style.css", "start.css"),
                              ("/* SCRIPT */", "app.js", "start.js")]:
        body = (HERE / file).read_text(encoding="utf8")
        if demo:
            body += "\n" + (HERE / extra).read_text(encoding="utf8")
        html = html.replace(mark, body)
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(html.replace("<!-- DATA -->", data).encode("utf8"))
    if site:
        (target.parent / "toolcallcheck-starter.zip").write_bytes(archive)
        (target.parent / "quickstart.png").write_bytes((HERE.parent / "docs/quickstart.png").read_bytes())


if __name__ == "__main__":
    build(Path(sys.argv[1]), Path(sys.argv[2]), "--demo" in sys.argv[3:], "--site" in sys.argv[3:])
