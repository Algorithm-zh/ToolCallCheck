package dev.toolcallcheck;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.databind.ObjectMapper;

import static dev.toolcallcheck.ToolCallCheck.Status.BOUND;

/** Replays requests that actually bound in an earlier version of a tool. */
public final class ContractDiff {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int FORMAT = 1;

    private ContractDiff() {}

    public enum Kind { TOOL_REMOVED, SCHEMA_REJECTED, BINDING_FAILED, VALUE_CHANGED }

    public record Sample(String input, Map<String, String> scalars) {
        public Sample {
            scalars = Collections.unmodifiableMap(new TreeMap<>(scalars));
        }
    }

    public record Contract(String signature, String schema, List<Sample> samples) {
        public Contract {
            samples = List.copyOf(samples);
            if (samples.isEmpty()) throw new IllegalArgumentException("No bound samples for " + signature);
        }
    }

    public record Change(String tool, Kind kind, String input, String before, String after, String detail) {}

    /** Scalar values and inputs remain strings to preserve exact integers in browsers. */
    public record Call(String input, Map<String, String> before, Map<String, String> after,
                       String status, String detail) {
        public Call {
            before = Collections.unmodifiableMap(new TreeMap<>(before));
            after = Collections.unmodifiableMap(new TreeMap<>(after));
        }
    }

    public record Trace(String before, String after, String beforeSchema, String afterSchema, List<Call> calls) {
        public Trace {
            calls = List.copyOf(calls);
        }
    }

    public record Report(int replayed, List<Change> changes, Map<String, Trace> traces) {
        public Report(int replayed, List<Change> changes) {
            this(replayed, changes, Map.of());
        }

        public Report {
            changes = List.copyOf(changes);
            traces = Collections.unmodifiableMap(new TreeMap<>(traces));
        }

        public long regressions() {
            return changes.stream().map(Change::tool).distinct().count();
        }

        public void verify() {
            if (!changes.isEmpty()) throw new AssertionError(regressions() + " changed tools. First: " + changes.get(0));
        }

        public void write(Path file) throws IOException {
            JSON.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), this);
        }
    }

    public record Snapshot(int format, Map<String, Contract> tools) {
        public Snapshot {
            if (format != FORMAT) throw new IllegalArgumentException("Unsupported snapshot format " + format);
            if (tools.isEmpty()) throw new IllegalArgumentException("No baseline tools");
            tools = Collections.unmodifiableMap(new TreeMap<>(tools));
        }

        public void write(Path file) throws IOException {
            JSON.writerWithDefaultPrettyPrinter().writeValue(file.toFile(), this);
        }

        /** Compare only previously bound requests. Newly added tools are allowed. */
        public Report compare(ToolCallCheck... candidates) {
            var current = index(candidates);
            var changes = new ArrayList<Change>();
            var traces = new TreeMap<String, Trace>();
            int replayed = 0;
            for (var entry : tools.entrySet()) {
                String name = entry.getKey();
                Contract original = entry.getValue();
                var tool = current.get(name);
                var calls = new ArrayList<Call>();
                if (tool == null) {
                    for (var sample : original.samples()) {
                        calls.add(new Call(sample.input(), sample.scalars(), Map.of(), Kind.TOOL_REMOVED.name(),
                                "No matching exposed tool name"));
                    }
                    traces.put(name, new Trace(original.signature(), "", original.schema(), "", calls));
                    changes.add(new Change(name, Kind.TOOL_REMOVED, original.samples().get(0).input(),
                            original.signature(), "", "No matching exposed tool name"));
                    continue;
                }
                for (var sample : original.samples()) {
                    var observed = tool.probe(sample.input());
                    replayed++;
                    if (observed.status() != BOUND) {
                        var kind = switch (observed.status()) {
                            case SCHEMA_REJECTED -> Kind.SCHEMA_REJECTED;
                            case BINDING_FAILED -> Kind.BINDING_FAILED;
                            default -> throw new IllegalArgumentException("Invalid baseline input " + sample.input());
                        };
                        changes.add(new Change(name, kind, sample.input(), original.signature(),
                                tool.signature(), observed.detail()));
                        calls.add(new Call(sample.input(), sample.scalars(), Map.of(), kind.name(), observed.detail()));
                        continue;
                    }
                    var actual = scalars(observed);
                    var details = new ArrayList<String>();
                    for (var field : sample.scalars().entrySet()) {
                        String key = field.getKey();
                        if (!field.getValue().equals(actual.get(key))) {
                            String value = actual.getOrDefault(key, "<missing or non-scalar>");
                            String detail = key + " changed from " + field.getValue() + " to " + value;
                            changes.add(new Change(name, Kind.VALUE_CHANGED, sample.input(), original.signature(),
                                    tool.signature(), detail));
                            details.add(detail);
                        }
                    }
                    calls.add(new Call(sample.input(), sample.scalars(), actual,
                            details.isEmpty() ? "UNCHANGED" : Kind.VALUE_CHANGED.name(), String.join("\n", details)));
                }
                traces.put(name, new Trace(original.signature(), tool.signature(), original.schema(), tool.inputSchema(), calls));
            }
            return new Report(replayed, changes, traces);
        }
    }

    public static Snapshot read(Path file) throws IOException {
        return JSON.readValue(file.toFile(), Snapshot.class);
    }

    public static Snapshot capture(ToolCallCheck... tools) {
        var contracts = new TreeMap<String, Contract>();
        index(tools).forEach((name, tool) -> {
            var exploration = tool.explore();
            if (exploration.truncated()) throw new IllegalArgumentException("Incomplete baseline for " + name);
            var inputs = new LinkedHashSet<String>();
            inputs.add(exploration.seed());
            exploration.trials().stream().flatMap(t -> t.requests().stream())
                    .filter(request -> request.status() == BOUND).forEach(r -> inputs.add(r.input()));
            var samples = new ArrayList<Sample>();
            for (String input : inputs) {
                var observation = tool.probe(input);
                if (observation.status() != BOUND) throw new IllegalStateException("Unstable baseline for " + name);
                samples.add(new Sample(input, scalars(observation)));
            }
            contracts.put(name, new Contract(tool.signature(), tool.inputSchema(), samples));
        });
        return new Snapshot(FORMAT, contracts);
    }

    private static Map<String, ToolCallCheck> index(ToolCallCheck[] tools) {
        var result = new TreeMap<String, ToolCallCheck>();
        for (var tool : tools) {
            if (result.putIfAbsent(tool.toolName(), tool) != null) {
                throw new IllegalArgumentException("Duplicate exposed tool name: " + tool.toolName());
            }
        }
        return result;
    }

    // Never serialize arbitrary DTOs. Compare numbers by value across different Java widths.
    private static Map<String, String> scalars(ToolCallCheck.Observation observation) {
        var values = new TreeMap<String, String>();
        observation.arguments().forEach((key, value) -> {
            if (value == null) values.put(key, "null");
            else if (value instanceof Boolean flag) values.put(key, flag.toString());
            else if (value instanceof String text) values.put(key, JSON.getNodeFactory().textNode(text).toString());
            else if (value instanceof Enum<?> item) values.put(key, "enum:" + item.name());
            else if (value instanceof Number number) {
                BigDecimal exact;
                if (value instanceof Double || value instanceof Float) {
                    if (!Double.isFinite(number.doubleValue())) {
                        values.put(key, number.toString());
                        return;
                    }
                    exact = new BigDecimal(number.doubleValue());
                } else {
                    exact = new BigDecimal(number.toString());
                }
                values.put(key, exact.stripTrailingZeros().toPlainString());
            }
        });
        return values;
    }
}
