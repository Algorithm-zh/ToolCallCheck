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

# Compile a fresh target to avoid reporting tools deleted by the current change.
(cd "$module" && build -Dmaven.compiler.parameters=true clean compile "$plugin" "-Dmdep.outputFile=$out/app.cp")
# Keep the target's framework jars. Both adapters compile against provided dependencies.
(cd "$GITHUB_ACTION_PATH" && build -Dframework.scope=provided -DincludeScope=runtime compile "$plugin" "-Dmdep.outputFile=$out/runner.cp")
classes="$module/target/classes"
cp="$GITHUB_ACTION_PATH/target/classes:$GITHUB_ACTION_PATH/src/test/resources:$(cat "$out/runner.cp"):$classes:$(cat "$out/app.cp")"
status=0
java -cp "$cp" dev.toolcallcheck.ScanCli "$classes" "$out" || status=$?
[[ -s "$out/counts.txt" && -s "$out/report.json" && -s "$out/summary.md" ]] || exit 1
cat "$out/summary.md" >> "$GITHUB_STEP_SUMMARY"
{
  cat "$out/counts.txt"
  echo "report=$out/report.json"
  echo "summary=$out/summary.md"
  echo "status=$status"
} >> "$GITHUB_OUTPUT"
