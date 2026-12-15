package dev.toolcallcheck;

import java.util.List;
import java.util.stream.Collectors;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Replay data for a single @Tool. Captured Java objects stay out of the report. */
public record ExplorationReport(String tool, String inputSchema, String seed, List<Trial> trials, boolean truncated) {
    private static final ObjectMapper JSON = new ObjectMapper();

    public enum Kind { OMIT, OMIT_PAIR, EXPLICIT_NULL, EMPTY_ARRAY, NUMBER_PAIR }

    public record Trial(Kind kind, List<String> paths, List<ScanReport.Request> requests, boolean collision) {
        public Trial {
            paths = List.copyOf(paths);
            requests = List.copyOf(requests);
        }

        public boolean bindingFailed() {
            return requests.stream().anyMatch(r -> r.status() == ToolCallCheck.Status.BINDING_FAILED);
        }
    }

    public ExplorationReport {
        trials = List.copyOf(trials);
    }

    public List<Trial> bindingFailures() {
        return trials.stream().filter(Trial::bindingFailed).toList();
    }

    public List<Trial> collisions() {
        return trials.stream().filter(Trial::collision).toList();
    }

    /** Equal arguments require a business decision. Only incomplete runs and binding failures fail here. */
    public void verify() {
        String failures = bindingFailures().stream().map(t -> t.kind() + " " + t.paths() + " " + t.requests())
                .collect(Collectors.joining("\n"));
        if (truncated || !failures.isEmpty()) {
            throw new AssertionError(tool + (truncated ? " (trial budget exhausted)" : "") + "\n" + failures);
        }
    }

    public String toJson() {
        try {
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize exploration", e);
        }
    }
}
