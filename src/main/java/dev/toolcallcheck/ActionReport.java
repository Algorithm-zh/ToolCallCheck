package dev.toolcallcheck;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;

import static dev.toolcallcheck.ScanReport.Outcome;
import static dev.toolcallcheck.ScanReport.Request;

record ActionReport(List<Result> results, List<String> errors) {
    record Result(String tool, Outcome outcome, String detail, Map<String, Request> failures) {}

    private long count(Outcome outcome) {
        return results.stream().filter(r -> r.outcome() == outcome).count();
    }

    long passed() { return count(Outcome.PASSED); }
    long failed() { return count(Outcome.FAILED); }
    long skipped() { return count(Outcome.SKIPPED); }
    boolean ok() { return errors.isEmpty() && !results.isEmpty() && results.size() == passed(); }

    void write(Path dir) throws IOException {
        Files.createDirectories(dir);
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(dir.resolve("report.json").toFile(), this);
        var title = "## ToolCallCheck\n\n%d passed · %d failed · %d skipped · %d errors\n\n"
                .formatted(passed(), failed(), skipped(), errors.size());
        var summary = new StringBuilder(title);
        errors.stream().limit(20).forEach(error -> summary.append("- ").append(cell(error)).append('\n'));
        if (!results.isEmpty()) {
            summary.append("\n| Tool | Result | Omitted field or diagnostic | Replay JSON |\n| --- | --- | --- | --- |\n");
            results.stream().sorted(Comparator.comparing(r -> r.outcome() == Outcome.PASSED))
                    .limit(60).forEach(r -> {
                        var note = r.failures().isEmpty() ? r.detail() : r.failures().entrySet().stream()
                                .map(e -> e.getKey() + " → " + e.getValue().status())
                                .collect(Collectors.joining(", "));
                        var inputs = r.failures().values().stream().map(Request::input)
                                .collect(Collectors.joining(" / "));
                        summary.append("| ").append(cell(r.tool())).append(" | ").append(r.outcome())
                                .append(" | ").append(cell(note)).append(" | ").append(cell(inputs)).append(" |\n");
                    });
        }
        summary.append("\nSee report.json for all methods, diagnostics and failing inputs.\n");
        Files.writeString(dir.resolve("summary.md"), summary);
        Files.writeString(dir.resolve("counts.txt"), "passed=" + passed() + "\nfailed=" + failed()
                + "\nskipped=" + skipped() + "\nerrors=" + errors.size() + "\n");
    }

    private static String cell(String text) {
        if (text.isBlank()) return "—";
        String value = text.length() > 300 ? text.substring(0, 300) + "…" : text;
        return "<code>" + value.replaceAll("\\p{Cntrl}", " ").replace("&", "&amp;")
                .replace("<", "&lt;").replace(">", "&gt;").replace("|", "&#124;")
                .replace("\u0060", "&#96;") + "</code>";
    }
}
