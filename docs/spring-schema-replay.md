# When adding a parameter changes another parameter's schema

Run the [JUnit replay](../src/test/java/dev/toolcallcheck/SpringSchemaReplayTest.java) from the ToolCallCheck checkout with JDK 21 and Maven.

```sh
mvn -Dtest=SpringSchemaReplayTest test
```

The default build uses Spring AI 2.1.0. The test passes when it reproduces the two unexpected outcomes below. No model, API key or server is required.

| Tool signature and framework | Right filter sends `code="GB"` | Right filter sends `label="GB"` |
| --- | --- | --- |
| Right parameter alone, both builds | Binds with code `GB` | Schema rejects |
| Both parameters, 2.1.0 | Schema rejects | Binds with code `null` |
| Both parameters, [proposed patch](https://github.com/Algorithm-zh/spring-ai/commit/056d8b84d2c12345ac140f8092b009ddb93368d5) | Binds with code `GB` | Schema rejects |

The left filter expects a label. The right filter expects a code. Each sits inside a recursive `Wrapper` that refers to a recursive `Filter`. In isolation both wrappers contain the same reference text, `#/$defs/Filter`. When Spring AI combines the parameter schemas it renames the second filter to `Filter_2`, but reuses the first wrapper. Both arguments now point to the label filter.

[PR #7656](https://github.com/spring-projects/spring-ai/pull/7656) resolves names before inserting definitions. If a referenced definition changes names, its enclosing definition may need a new name too. The replay checks the actual Java record captured at the method boundary. The tool body never runs.

## Compare the proposed fix

In a separate directory, build the [pinned commit](https://github.com/Algorithm-zh/spring-ai/commit/056d8b84d2c12345ac140f8092b009ddb93368d5) with JDK 21. This installs the Spring AI snapshot into your local Maven repository. Use `mvnw.cmd` on Windows.

```sh
GIT_LFS_SKIP_SMUDGE=1 git clone --single-branch --branch codex/schema-definition-references https://github.com/Algorithm-zh/spring-ai.git
cd spring-ai
git switch --detach 056d8b84d2c12345ac140f8092b009ddb93368d5
./mvnw -am -pl spring-ai-model -DskipTests install
```

Back in ToolCallCheck, run the same test using that Maven repository.

```sh
mvn "-Dspring-ai.version=2.1.1-SNAPSHOT" -Dtest=SpringSchemaReplayTest test
```

Use the exact commit when comparing results. A snapshot version alone does not identify the patch. The replay runs only for these two version strings. The second run checks that the left label remains `UK` and the right code is `GB`.
