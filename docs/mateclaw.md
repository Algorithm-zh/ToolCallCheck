# Do the generated media schemas match the descriptions?

MateClaw's [music tool](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/music/MusicGenerateTool.java#L24-L30) describes lyrics as optional. Its [3D tool](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/model3d/Model3dGenerateTool.java#L28-L34) supports a text prompt without a reference image. Both generated schemas include the corresponding field in `required` at commit `28f94e069c0cd4063abba0862622d842a2574953`.

## Local reproduction

Compile the linked service module with JDK 21 and Maven, retaining parameter names. Run the following checks with ToolCallCheck 0.4.0, the compiled module and its dependencies on the test classpath. Use the Spring AI 2.1.0 adapter and networknt 1.5.7 as in this repository. The module also has a different networknt major version, so use an isolated test classpath with ToolCallCheck's dependencies first.

```java
import dev.toolcallcheck.ToolCallCheck;
import org.junit.jupiter.api.Test;
import vip.mate.tool.music.MusicGenerateTool;
import vip.mate.tool.model3d.Model3dGenerateTool;

class MediaInputsTest {
    @Test void optionalLyrics() {
        ToolCallCheck.inspect(MusicGenerateTool.class, "music_generate")
            .verify("""
                {"prompt":"Jazz","lyrics":"la","instrumental":true}
                """, "lyrics");
    }

    @Test void optionalImage() {
        ToolCallCheck.inspect(Model3dGenerateTool.class, "model3d_generate")
            .verify("""
                {"prompt":"Cup","imageUrl":"https://example.com/a.jpg",
                 "model":"test","enableTexture":true,"enablePbr":false}
                """, "imageUrl");
    }
}
```

Each test starts with a complete request and asserts that a named field can be omitted. This assertion matters because a generic scan cannot infer optionality from a natural-language description.

| Omitted field | Original schema | Local change to the field's `@ToolParam` | Captured value |
| --- | --- | --- | --- |
| `lyrics` | SCHEMA_REJECTED | `required = false` | BOUND with `lyrics = null` |
| `imageUrl` | SCHEMA_REJECTED | `required = false` | BOUND with `imageUrl = null` |

A separate check inspected the schema returned by Spring AI's own `ToolCallbacks.from` in two local JUnit tests. Both failed before the change and passed afterward. Each test requires `prompt` to remain mandatory and the optional field to remain in `properties`.

The service module was compiled locally with the Playwright browser driver bundle excluded during dependency resolution. These checks used the compiled tool classes with mock receivers. No media jobs ran. The HTML demo uses small reconstructed fixtures so it can run without MateClaw. The [upstream pull request](https://github.com/mateaix/mateclaw/pull/710) was opened as a draft. The [GitHub Action](github-action.md) can enforce these promises with the following input in a compatible Maven module.

```yaml
expect-optional: |
  vip.mate.tool.music.MusicGenerateTool#music_generate.lyrics
  vip.mate.tool.model3d.Model3dGenerateTool#model3d_generate.imageUrl
```
