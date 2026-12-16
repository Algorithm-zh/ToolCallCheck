#!/usr/bin/env bash
set -euo pipefail
module="$GITHUB_WORKSPACE/$TCC_MODULE"
out=$(mktemp -d "$RUNNER_TEMP/toolcallcheck.XXXXXXXX")
plugin=org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath

build() {
  local log="$out/build.log"
  for attempt in 1 2 3; do
    if mvn -B -ntp -U "$@" 2>&1 | tee "$log"; then return 0; fi
    if [[ "$attempt" == 3 ]] || ! grep -Eqi 'Could not transfer artifact.*(429|Too Many Requests)' "$log"; then
      return 1
    fi
    sleep "$((15 * attempt))"
  done
}

# Keep the target's framework jars. Both adapters compile against provided dependencies.
(cd "$GITHUB_ACTION_PATH" && build -Dframework.scope=provided -DincludeScope=runtime compile "$plugin" "-Dmdep.outputFile=$out/runner.cp")
runner="$GITHUB_ACTION_PATH/target/classes:$GITHUB_ACTION_PATH/src/test/resources:$(cat "$out/runner.cp")"

scan_module() {
  local dir=$1 dest=$2
  shift 2
  mkdir -p "$dest"
  # Always compile fresh classes. Never put both versions on a single classpath.
  (cd "$dir" && build -Dmaven.compiler.parameters=true clean compile "$plugin" "-Dmdep.outputFile=$dest/app.cp")
  local cp="$runner:$dir/target/classes:$(cat "$dest/app.cp")"
  java -cp "$cp" dev.toolcallcheck.ScanCli "$dir/target/classes" "$dest" "$@" || status=$?
  [[ -s "$dest/counts.txt" && -s "$dest/report.json" && -s "$dest/summary.md" ]] || exit 1
}

status=0
if [[ -n "$TCC_BASE" ]]; then
  base="$GITHUB_WORKSPACE/$TCC_BASE"
  if [[ "$base" -ef "$module" ]]; then
    echo "::error::base-directory and working-directory must be different modules."
    exit 1
  fi
  scan_module "$base" "$out/base" capture
  if [[ "$status" == 0 ]]; then
    cp "$out/base/baseline.json" "$out/baseline.json"
    scan_module "$module" "$out" "$out/baseline.json"
  else
    echo '## Baseline capture failed' >> "$GITHUB_STEP_SUMMARY"
    out="$out/base"
  fi
else
  scan_module "$module" "$out"
fi

if [[ -f "$out/diff.json" ]]; then
  python3 "$GITHUB_ACTION_PATH/web/build.py" "$out/diff.json" "$out/viewer.html"
fi
cat "$out/summary.md" >> "$GITHUB_STEP_SUMMARY"
{
  cat "$out/counts.txt"
  echo "report=$out/report.json"
  echo "summary=$out/summary.md"
  if [[ -f "$out/diff.json" ]]; then echo "diff=$out/diff.json"; fi
  if [[ -f "$out/baseline.json" ]]; then echo "baseline=$out/baseline.json"; fi
  if [[ -f "$out/viewer.html" ]]; then echo "viewer=$out/viewer.html"; fi
  echo "status=$status"
} >> "$GITHUB_OUTPUT"
