package dev.toolcallcheck;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import static org.junit.jupiter.api.Assertions.*;

class ScanCliTest {
    @TempDir Path root;
    public static class Music {
        @Tool public String play(String prompt, @ToolParam(description = "optional") String lyrics) {
            throw new AssertionError("Real method ran");
        }
    }

    static class Unrelated {
        static { if (System.nanoTime() != 0) throw new AssertionError("Unrelated class initialized"); }
        public void ordinary() {}
    }

    private void copy(Class<?> type) throws IOException {
        String name = type.getName().replace('.', '/') + ".class";
        try (var bytes = Objects.requireNonNull(type.getClassLoader().getResourceAsStream(name))) {
            Files.createDirectories(root.resolve(name).getParent());
            Files.copy(bytes, root.resolve(name));
        }
    }

    @Test void ambiguousParametersBlockCaptureWithoutHidingOtherTools() throws Exception {
        copy(LangChainTest.Routes.class);
        var out = root.resolve("report");
        assertFalse(ScanCli.run(root, out, "capture", "", ""));
        assertFalse(Files.exists(out.resolve("baseline.json")));
        assertTrue(Files.readString(out.resolve("summary.md")).contains("1 passed · 2 failed · 0 skipped · 0 errors"));
        var scan = ScanCli.scan(root, "", LangChainTest.Routes.class.getName() + "#weather.city");
        assertTrue(scan.errors().isEmpty());
        assertEquals(3, scan.failed());
    }

    @Test void findsBothFrameworksWithoutStartingTheApplication() throws Exception {
        copy(Unrelated.class);
        copy(ToolScanTest.Fixed.class);
        copy(LangChainTest.Search.class);
        var result = ScanCli.scan(root, "dev.toolcallcheck", ToolScanTest.Fixed.class.getName() + "#find.archived");
        assertEquals(4, result.passed());
        assertTrue(result.ok());
        assertFalse(ScanCli.scan(root, "dev.tool", "").ok());
    }

    @Test void strictModeRejectsSkippedMethodsAndKeepsTheReducedInput() throws Exception {
        copy(ToolScanTest.Unsupported.class);
        copy(ToolScanTest.Inventory.class);
        var result = ScanCli.scan(root, "", "");
        assertEquals(1, result.failed());
        assertEquals(3, result.skipped());
        assertFalse(result.ok());
        result.write(root);
        var json = new ObjectMapper().readTree(root.resolve("report.json").toFile());
        assertTrue(json.path("results").findValues("archived").stream()
                .anyMatch(node -> node.path("input").asText().contains("category")));
        assertTrue(Files.readString(root.resolve("summary.md")).contains("archived"));
    }

    @Test void explicitOptionalityCatchesRequiredFieldsAndStaleRules() throws Exception {
        copy(Music.class);
        assertTrue(ScanCli.scan(root, "", "").ok());
        String rule = Music.class.getName() + "#play.lyrics";
        var result = ScanCli.scan(root, "", rule);
        assertEquals(1, result.failed());
        assertEquals(ToolCallCheck.Status.SCHEMA_REJECTED,
                result.results().get(0).failures().get("lyrics").status());
        assertFalse(ScanCli.scan(root, "", rule + "Typo").ok());
        assertFalse(ScanCli.scan(root, "", "example.Missing#run.field").ok());
    }

    @Test void diffArtifactsSurviveARejectedRequestAndAnEntireRemoval() throws Exception {
        copy(ContractDiffTest.Before.class);
        var output = root.resolve("reports");
        assertTrue(ScanCli.run(root, output, "capture", "", "some.new#policy.field"));
        String snapshot = output.resolve("baseline.json").toString();
        Path candidate = Files.createDirectory(root.resolve("new"));
        assertFalse(ScanCli.run(candidate, output, snapshot, "", ""));
        assertTrue(Files.readString(output.resolve("diff.json")).contains("TOOL_REMOVED"));
        String name = ContractDiffTest.After.class.getName().replace('.', '/') + ".class";
        Files.createDirectories(candidate.resolve(name).getParent());
        try (var bytes = Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream(name))) {
            Files.copy(bytes, candidate.resolve(name));
        }
        assertFalse(ScanCli.run(candidate, output, snapshot, "", ""));
        assertTrue(Files.readString(output.resolve("summary.md")).contains("2147483648"));
        assertTrue(Files.readString(output.resolve("counts.txt")).contains("regressions=4"));
    }

    @Test void identicalModulesPassAndDoNotCountPriorRejections() throws Exception {
        copy(ContractDiffTest.Before.class);
        Path out = root.resolve("report");
        assertTrue(ScanCli.run(root, out, "capture", "", ""));
        assertTrue(ScanCli.run(root, out, out.resolve("baseline.json").toString(), "", ""));
        assertTrue(Files.readString(out.resolve("counts.txt")).contains("regressions=0"));
    }

    @Test void unsupportedBaselineCannotGiveAPassingDiff() throws Exception {
        copy(ToolScanTest.Unsupported.class);
        assertFalse(ScanCli.run(root, root.resolve("reports"), "capture", "", ""));
        assertFalse(Files.exists(root.resolve("reports/baseline.json")));
    }

    @Test void emptyDirectoryNeverProducesAGreenCheck() throws Exception {
        var result = ScanCli.scan(root, "", "");
        assertFalse(result.ok());
        result.write(root);
        assertTrue(Files.readString(root.resolve("summary.md")).contains("No @Tool"));
    }
}
