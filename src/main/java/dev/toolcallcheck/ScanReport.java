package dev.toolcallcheck;

import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.tool.annotation.Tool;

import static dev.toolcallcheck.ToolCallCheck.Status;

/** The generated requests are recorded, never the bound DTOs or receiver. */
public record ScanReport(String owner, List<ToolResult> tools) {
    private static final ObjectMapper JSON = new ObjectMapper();

    public enum Outcome { PASSED, FAILED, SKIPPED }

    public record Request(String input, Status status, String detail) {
        static Request from(ToolCallCheck.Observation observation) {
            return new Request(observation.input(), observation.status(), observation.detail());
        }
    }

    public record ToolResult(String method, String signature, Outcome outcome, String seed,
                             List<Request> requests, Map<String, Request> failures, String detail) {
        public ToolResult {
            requests = List.copyOf(requests);
            failures = Collections.unmodifiableMap(new LinkedHashMap<>(failures));
        }
    }

    public ScanReport {
        if (tools.isEmpty()) throw new IllegalArgumentException("No declared @Tool methods on " + owner);
        tools = List.copyOf(tools);
    }

    static ScanReport scan(Class<?> owner) {
        var tools = Arrays.stream(owner.getDeclaredMethods())
                .filter(m -> !m.isSynthetic() && m.isAnnotationPresent(Tool.class))
                .sorted(Comparator.comparing(Method::getName).thenComparing(Method::toGenericString))
                .map(ScanReport::check).toList();
        return new ScanReport(owner.getName(), tools);
    }

    private static ToolResult check(Method method) {
        String name = method.getName();
        String signature = method.toGenericString();
        String seed = "";
        var requests = new ArrayList<Request>();
        var failures = new LinkedHashMap<String, Request>();
        ToolCallCheck tool;
        try {
            tool = ToolCallCheck.inspect(method.getDeclaringClass(), name);
            seed = SchemaExample.generate(JSON.readTree(tool.inputSchema())).toString();
        } catch (IllegalArgumentException | JsonProcessingException ex) {
            return new ToolResult(name, signature, Outcome.SKIPPED, seed, requests, failures, ex.getMessage());
        }
        var baseline = Request.from(tool.probe(seed));
        requests.add(baseline);
        if (baseline.status() != Status.BOUND) {
            // A synthetic value may not match the application's domain, e.g. a date or UUID.
            return new ToolResult(name, signature, Outcome.SKIPPED, seed, requests, failures,
                    "Cannot establish a baseline: " + baseline.detail());
        }
        tool.probeOmissions(seed).forEach((field, observation) -> {
            var request = Request.from(observation);
            requests.add(request);
            if (request.status() == Status.BINDING_FAILED || request.status() == Status.INVALID_JSON) {
                failures.put(field, request);
            }
        });
        Outcome outcome = failures.isEmpty() ? Outcome.PASSED : Outcome.FAILED;
        return new ToolResult(name, signature, outcome, seed, requests, failures, "");
    }

    /** Refuse incomplete coverage. Use tools() to review individual unsupported signatures. */
    public void verify() {
        String diagnostics = tools.stream().filter(t -> t.outcome() != Outcome.PASSED)
                .map(t -> t.signature() + " " + t.outcome() + " "
                        + (t.failures().isEmpty() ? t.detail() : t.failures()))
                .collect(Collectors.joining("\n"));
        if (!diagnostics.isEmpty()) throw new AssertionError(diagnostics);
    }

    public String toJson() {
        try {
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize scan results", e);
        }
    }
}
