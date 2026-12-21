# Install ToolCallCheck

For a Maven project, add the [test dependency](../README.md#use-in-a-spring-ai-or-langchain4j-project). [ToolCallCheck 0.8.1](https://central.sonatype.com/artifact/io.github.algorithm-zh/toolcallcheck/0.8.1) is available from Maven Central. No extra repository or local install is required.

For Gradle Kotlin DSL, keep the framework dependency in your project and add the following line to `dependencies`.

```kotlin
testImplementation("io.github.algorithm-zh:toolcallcheck:0.8.1")
```

## Install the signed GitHub release manually

The v0.8.1 [release](https://github.com/Algorithm-zh/ToolCallCheck/releases/tag/v0.8.1) includes the binary, sources, Javadoc and POM. The following commands use GitHub CLI and Maven to install them into your local repository. Run them in an empty directory.

```sh
gh release download v0.8.1 --repo Algorithm-zh/ToolCallCheck --pattern 'toolcallcheck-0.8.1*' --pattern SHA256SUMS.txt
sha256sum --check --ignore-missing SHA256SUMS.txt
mvn org.apache.maven.plugins:maven-install-plugin:3.1.4:install-file "-Dfile=toolcallcheck-0.8.1.jar" "-DpomFile=toolcallcheck-0.8.1.pom" "-Dsources=toolcallcheck-0.8.1-sources.jar" "-Djavadoc=toolcallcheck-0.8.1-javadoc.jar"
```

Check that all four files passed. On Windows, Git Bash includes `sha256sum`. Then add the [test dependency](../README.md#use-in-a-spring-ai-or-langchain4j-project).

## Verify the signed bundle

The release also includes `central-bundle.zip`. From a checkout of the same tag, use Python 3.9+ and GnuPG to verify the four detached signatures, 16 digests, archive contents and POM against the [public signing key](https://keyserver.ubuntu.com/pks/lookup?op=get&search=0x01497E4A0A2DD6C763E81909639F09D4A77BBFA9&options=mr).

```sh
gh release download v0.8.1 --repo Algorithm-zh/ToolCallCheck --pattern central-bundle.zip --dir target
curl -fsS 'https://keyserver.ubuntu.com/pks/lookup?op=get&search=0x01497E4A0A2DD6C763E81909639F09D4A77BBFA9&options=mr' -o target/public.asc
python3 scripts/verify-central.py target/central-bundle.zip target/public.asc
```

Compare the printed SHA-256 hashes with your downloaded files. The verifier uses an isolated keyring and checks fingerprint `01497E4A0A2DD6C763E81909639F09D4A77BBFA9`. GPG may report unknown trust in the temporary keyring.

## Release maintainers

1. Match the POM version to a reviewed release tag. Only dispatch [Maven Central](https://github.com/Algorithm-zh/ToolCallCheck/actions/workflows/central.yml) on that tag. The default run uses `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE` to produce a signed artifact. The [Sonatype plugin](https://central.sonatype.org/publish/publish-portal-maven/) has `skipUpload` enabled. Running `mvn -Pcentral clean deploy` with `MAVEN_GPG_KEY` and `MAVEN_GPG_PASSPHRASE` set also builds the archive locally.
2. Download the verified workflow artifact, attach its inner `central-bundle.zip` to the GitHub release, and extract the four individual files from that same ZIP.
3. For a Central release, first verify the [namespace](https://central.sonatype.org/register/namespace/) `io.github.algorithm-zh` and set `CENTRAL_USERNAME` and `CENTRAL_PASSWORD` from a [Portal token](https://central.sonatype.org/publish/generate-portal-token/).
4. Dispatch the workflow on the same tag with **Publish** checked. This rechecks the release ZIP and submits those bytes for [automatic publication](https://central.sonatype.org/publish/publish-portal-api/). If polling stops early, inspect the deployment ID before retrying. Confirm the coordinate resolves before announcing Central availability.
