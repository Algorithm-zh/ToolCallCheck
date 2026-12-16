"""Read pinned Git objects, parse selected Java sources, and rebuild the public index."""
import argparse
import csv
import hashlib
import io
import re
from pathlib import Path
import subprocess
import tempfile
from urllib.parse import quote

ROOT = Path(__file__).resolve().parents[1]
PINS = Path(__file__).with_name("repos.txt")
AUDIT = ROOT / "src/main/java/dev/toolcallcheck/SourceAudit.java"


def git(repo, *args, **kw):
    return subprocess.run(["git", "-c", "core.longpaths=true", "-C", str(repo), *args],
                          stdout=subprocess.PIPE, **kw)


def repository(name, sha, caches):
    for base in caches:
        for path in (base / name, base / name.split("/")[1]):
            if path.is_dir() and git(path, "cat-file", "-e", sha + "^{commit}",
                                     stderr=subprocess.DEVNULL).returncode == 0:
                return path
    repo = ROOT / ".local" / "benchmark" / name
    repo.mkdir(parents=True, exist_ok=True)
    git(repo, "init", "--bare", "-q", check=True)
    git(repo, "fetch", "-q", "--depth=1", "https://github.com/" + name + ".git", sha, check=True)
    return repo


def sources(repo, sha):
    # Match candidate files only. The Java parser decides what is a tool method.
    files = git(repo, "grep", "-z", "-l", "-F", "Tool", sha, "--", "*.java")
    if files.returncode not in (0, 1):
        raise RuntimeError("git grep failed for " + sha)
    specs = [s for s in files.stdout.split(b"\0") if s and
             b"/src/main/java/" in b"/" + s.split(b":", 1)[1]]
    if not specs:
        return
    if any(b"\n" in spec for spec in specs):
        raise ValueError("Unsupported newline in a source path")
    blobs = io.BytesIO(git(repo, "cat-file", "--batch", input=b"\n".join(specs) + b"\n",
                           check=True).stdout)
    for spec in specs:
        _, kind, length = blobs.readline().split()
        if kind != b"blob":
            raise RuntimeError("Expected git blob")
        content = blobs.read(int(length))
        if blobs.read(1) != b"\n":
            raise RuntimeError("Truncated git blob")
        if b"/resources/" in b"/" + spec.split(b":", 1)[1]:
            continue
        if re.search(rb"@\s*(?:[\w.]+\.)?Tool\b", content):
            yield spec.split(b":", 1)[1].decode("utf-8"), content


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", action="append", type=Path, default=[])
    parser.add_argument("--output", type=Path, default=ROOT / "target" / "benchmark")
    parser.add_argument("--java", default="java")
    parser.add_argument("--check", action="store_true", help="Compare to the published CSV files")
    args = parser.parse_args()
    if args.check and args.output.resolve() == PINS.parent.resolve():
        parser.error("--check needs a separate output directory")
    args.output.mkdir(parents=True, exist_ok=True)
    pins = [line.split() for line in PINS.read_text(encoding="utf-8").splitlines() if line.strip()]
    entries = {}
    with tempfile.TemporaryDirectory() as tmp:
        directory = Path(tmp)
        for name, sha in pins:
            repo = repository(name, sha, args.cache + [ROOT / ".local" / "benchmark"])
            count = 0
            for path, content in sources(repo, sha):
                file = "%06d.java" % len(entries)
                (directory / file).write_bytes(content)
                entries[file] = (name, sha, path, hashlib.sha256(content).hexdigest())
                count += 1
            print(name, count, flush=True)
        index = directory / "raw.csv"
        subprocess.run([args.java, "-Duser.language=en", str(AUDIT), str(directory), str(index)], check=True)
        with index.open(encoding="utf-8", newline="") as stream:
            rows = list(csv.DictReader(stream))
    for row in rows:
        name, sha, path, digest = entries[row.pop("file")]
        row["repository"] = name
        row["sha256"] = digest
        row["source"] = "https://github.com/%s/blob/%s/%s#L%s" % (
            name, sha, quote(path), row.pop("line"))
    fields = ["repository", "framework", "owner", "method", "methodLine", "parameter",
              "type", "presence", "finding", "source", "sha256"]
    with (args.output / "parameters.csv").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields, lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    with (args.output / "coverage.csv").open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream, lineterminator="\n")
        writer.writerow(["repository", "parsedFiles", "toolFiles", "methods", "parameters", "flags"])
        for name, _ in pins:
            subset = [row for row in rows if row["repository"] == name]
            writer.writerow([name, sum(e[0] == name for e in entries.values()),
                             len({row["source"].split("#")[0] for row in subset}),
                             len({(r["source"].split("#")[0], r["owner"], r["method"], r["methodLine"])
                                  for r in subset}),
                             sum(bool(row["parameter"]) for row in subset),
                             sum(bool(row["finding"]) for row in subset)])

    if args.check:
        for file in ("coverage.csv", "parameters.csv"):
            if (args.output / file).read_bytes() != (PINS.parent / file).read_bytes():
                raise SystemExit(file + " differs from the published snapshot")
        print("Both CSV files match the pinned snapshot.")


if __name__ == "__main__":
    main()
