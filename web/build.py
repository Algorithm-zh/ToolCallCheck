"""Bundle one comparison and the public benchmark into a standalone HTML file."""
import csv
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
BENCH = HERE.parent / "benchmark"


def rows(file):
    with (BENCH / file).open(encoding="utf8", newline="") as stream:
        return list(csv.DictReader(stream))


def build(source, target, demo):
    report = json.loads(source.read_text(encoding="utf8"))
    if not report.get("traces"):
        raise ValueError("Expected a ToolCallCheck 0.8+ diff.json with traces")
    audit = rows("coverage.csv")
    pins = dict(line.split() for line in (BENCH / "repos.txt").read_text(encoding="utf8").splitlines())
    for row in audit:
        row["commit"] = pins[row["repository"]]
    flags = [{k: r[k] for k in ("repository", "parameter", "method", "source")}
             for r in rows("parameters.csv") if r["finding"]]
    data = json.dumps(dict(report=report, demo=demo, audit=audit, flags=flags), ensure_ascii=True,
                      separators=(",", ":")).replace("<", "\\u003c")
    html = (HERE / "index.html").read_text(encoding="utf8")
    for mark, file in [("/* STYLE */", "style.css"), ("/* SCRIPT */", "app.js")]:
        html = html.replace(mark, (HERE / file).read_text(encoding="utf8"))
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(html.replace("<!-- DATA -->", data).encode("utf8"))


if __name__ == "__main__":
    build(Path(sys.argv[1]), Path(sys.argv[2]), "--demo" in sys.argv[3:])
