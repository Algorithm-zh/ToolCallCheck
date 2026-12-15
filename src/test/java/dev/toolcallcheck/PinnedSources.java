package dev.toolcallcheck;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import javax.tools.ToolProvider;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class PinnedSources {
    private PinnedSources() {}

    static void compile(Path classes, String... names) throws Exception {
        List<String> pins;
        try (var reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(PinnedSources.class.getResourceAsStream("/upstream.txt")),
                StandardCharsets.UTF_8))) {
            pins = reader.lines().toList();
        }
        var args = new ArrayList<>(List.of("-proc:none", "-parameters", "--release", "17",
                "-encoding", "UTF-8", "-d", classes.toString()));
        for (String name : names) {
            var pin = pins.stream().filter(line -> line.endsWith("/" + name)).findFirst().orElseThrow();
            Path source = Path.of(".local", name);
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source));
            assertEquals(pin.split(" ")[0], HexFormat.of().formatHex(hash), "Unexpected source for " + name);
            args.add(source.toString());
        }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)));
    }
}
