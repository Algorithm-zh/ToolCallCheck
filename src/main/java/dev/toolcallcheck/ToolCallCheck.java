package dev.toolcallcheck;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import org.mockito.Mockito;

/** Probes a trusted local @Tool using the framework's binder and a recording receiver. */
public final class ToolCallCheck {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final JsonSchemaFactory VALIDATOR =
            JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);

    public enum Status { INVALID_JSON, SCHEMA_REJECTED, BINDING_FAILED, BOUND }
    public enum Verdict { UNCOMPARABLE, COLLISION, DISTINCT }

    public enum Change { SAME_ARGUMENTS, ARGUMENTS_CHANGED, STATUS_CHANGED, UNCOMPARABLE }

    public record Replay(Observation left, Observation right) {
        public Change verdict() {
            if (left.status() != right.status()) return Change.STATUS_CHANGED;
            if (left.status() != Status.BOUND) return Change.UNCOMPARABLE;
            return sameArguments(left, right) ? Change.SAME_ARGUMENTS : Change.ARGUMENTS_CHANGED;
        }

        public void requireSameArguments() {
            if (verdict() != Change.SAME_ARGUMENTS) {
                throw new AssertionError(verdict() + " for " + left + " vs " + right);
            }
        }
    }

    private static boolean sameArguments(Observation left, Observation right) {
        var a = left.arguments();
        var b = right.arguments();
        return a.keySet().equals(b.keySet())
                && a.keySet().stream().allMatch(k -> Objects.deepEquals(a.get(k), b.get(k)));
    }

    /** Replay one request against two tool contracts, including different frameworks. */
    public Replay compareWith(ToolCallCheck other, String input) {
        Objects.requireNonNull(other, "other");
        return new Replay(probe(input), other.probe(input));
    }

    public record Comparison(Observation left, Observation right) {
        public Verdict verdict() {
            if (left.status() != Status.BOUND || right.status() != Status.BOUND) {
                return Verdict.UNCOMPARABLE;
            }
            return sameArguments(left, right) ? Verdict.COLLISION : Verdict.DISTINCT;
        }

        public void requireDistinct() {
            if (verdict() != Verdict.DISTINCT) {
                throw new AssertionError(verdict() + " for " + left + " vs " + right);
            }
        }
    }

    public record Observation(Status status, String input, Map<String, Object> arguments, String detail) {
        public Observation {
            // Missing reference arguments deliberately retain a null value.
            arguments = Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
        }

        /** Assert that one top-level integer arrived with its original mathematical value. */
        public void requireExactInteger(String field) {
            if (status != Status.BOUND) throw new AssertionError(status + " for " + input);
            var expected = object(input).path(field);
            if (!expected.isNumber() || !expected.canConvertToExactIntegral()) {
                throw new IllegalArgumentException("Expected an integer in the input field " + field);
            }
            Object actual = arguments.get(field);
            if (actual instanceof Number number) {
                if (number instanceof Double || number instanceof Float) {
                    double value = number.doubleValue();
                    if (Double.isFinite(value) && expected.decimalValue().compareTo(new BigDecimal(value)) == 0) return;
                } else if (expected.decimalValue().compareTo(new BigDecimal(number.toString())) == 0) {
                    return;
                }
            }
            throw new AssertionError(field + " expected " + expected + " but received " + actual + " for " + input);
        }
    }

    private final Method method;
    private final ToolBinding binding;
    private final String inputSchema;
    private final JsonSchema schema;

    static final class DuplicateParameter extends IllegalArgumentException {
        DuplicateParameter(String tool, String name, String first, String second) {
            super("Tool '%s' exposes '%s' for both '%s' and '%s'".formatted(tool, name, first, second));
        }
    }

    private ToolCallCheck(Method method, ToolBinding binding, String inputSchema) {
        this.method = method;
        this.binding = binding;
        this.inputSchema = inputSchema;
        this.schema = VALIDATOR.getSchema(inputSchema);
    }

    /** Generate a baseline and probe single-field omissions for each declared tool. */
    public static ScanReport scan(Class<?> owner) {
        return ScanReport.scan(owner);
    }

    public static ToolCallCheck inspect(Class<?> owner, String name) {
        var methods = Arrays.stream(owner.getDeclaredMethods())
                .filter(m -> !m.isSynthetic() && m.getName().equals(name) && ToolBinding.supports(m))
                .toList();
        if (methods.size() != 1) {
            throw new IllegalArgumentException("Expected one declared @Tool method named " + name);
        }
        Method method = methods.get(0);
        int flags = method.getModifiers();
        if (Modifier.isFinal(owner.getModifiers()) || owner.isSealed() || !Modifier.isPublic(flags)
                || Modifier.isFinal(flags) || Modifier.isStatic(flags) || Modifier.isNative(flags)) {
            throw new IllegalArgumentException("Require an overridable public instance method: " + method);
        }
        if (Arrays.stream(method.getParameters()).anyMatch(p -> !p.isNamePresent())) {
            throw new IllegalArgumentException("Compile with -parameters: " + owner.getName());
        }
        var binding = ToolBinding.create(method);
        return new ToolCallCheck(method, binding, binding.schema());
    }

    /** Name sent to the model, independent of the Java method name. */
    public String toolName() {
        return binding.name();
    }

    String signature() {
        return method.toGenericString();
    }

    public String inputSchema() {
        return inputSchema;
    }

    /** Explore nested fields and numeric boundaries from a schema-generated baseline. */
    public ExplorationReport explore() {
        return explore(SchemaExample.generate(object(inputSchema())).toString());
    }

    public ExplorationReport explore(String seed) {
        return explore(seed, 128);
    }

    /** The budget counts trials. A numeric trial makes two observations. */
    public ExplorationReport explore(String seed, int maxTrials) {
        if (maxTrials < 1) throw new IllegalArgumentException("maxTrials must be positive");
        var baseline = probe(seed);
        if (baseline.status() != Status.BOUND) {
            throw new IllegalArgumentException("Expected a bindable example, got " + baseline);
        }
        return new InputExplorer(this, object(seed), maxTrials).run(binding.name());
    }

    /** Opt into a modified contract. Nullability and key presence are independent. */
    public ToolCallCheck allowExplicitNull(String field) {
        var root = object(inputSchema());
        var properties = (ObjectNode) root.get("properties");
        if (!properties.has(field)) {
            throw new IllegalArgumentException("Unknown parameter: " + field);
        }
        var original = properties.get(field);
        var options = properties.putObject(field).putArray("anyOf");
        options.add(original);
        options.addObject().put("type", "null");
        return new ToolCallCheck(method, binding, root.toString());
    }

    /** Use only when the application expects different arguments for these two requests. */
    public Comparison distinguish(String first, String second) {
        var left = probe(first);
        var right = probe(second);
        if (left.status() == Status.BOUND && right.status() == Status.BOUND
                && object(first).equals(object(second))) {
            throw new IllegalArgumentException("Supply two different JSON objects");
        }
        return new Comparison(left, right);
    }

    /** Remove one supplied top-level field per case. Include required fields as controls. */
    public Map<String, Observation> omissions(String seed) {
        var baseline = probe(seed);
        if (baseline.status() != Status.BOUND) {
            throw new IllegalArgumentException("Expected a bindable example, got " + baseline);
        }
        return probeOmissions(seed);
    }

    Map<String, Observation> probeOmissions(String seed) {
        var input = object(seed);
        var results = new LinkedHashMap<String, Observation>();
        input.fieldNames().forEachRemaining(field -> {
            var copy = input.deepCopy();
            copy.remove(field);
            results.put(field, probe(copy.toString()));
        });
        return Collections.unmodifiableMap(results);
    }

    /**
     * Check every schema-admissible single omission. Names supplied by the caller must
     * also be omittable according to the schema, even if the declaration says otherwise.
     */
    public void verify(String seed, String... expectedOptional) {
        var cases = omissions(seed);
        var promised = Set.of(expectedOptional);
        for (String field : promised) {
            if (!cases.containsKey(field)) {
                throw new IllegalArgumentException("Include " + field + " in the baseline example");
            }
        }
        cases.forEach((field, result) -> {
            if (result.status() != Status.BOUND
                    && (result.status() != Status.SCHEMA_REJECTED || promised.contains(field))) {
                throw new AssertionError(binding.name() + " " + result.status() + " without " + field
                        + " for " + result.input() + " — " + result.detail());
            }
        });
    }

    static ObjectNode object(String json) {
        try {
            return (ObjectNode) JSON.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Invalid JSON object", e);
        }
    }

    public Observation probe(String input) {
        Objects.requireNonNull(input, "input");
        JsonNode node;
        try {
            node = JSON.readTree(input);
        } catch (JsonProcessingException e) {
            return new Observation(Status.INVALID_JSON, input, Map.of(), e.getOriginalMessage());
        }
        if (node.isMissingNode()) {
            return new Observation(Status.INVALID_JSON, input, Map.of(), "Empty input");
        }
        var violations = schema.validate(node);
        if (!violations.isEmpty()) {
            String message = violations.stream().map(v -> v.getMessage()).sorted().collect(Collectors.joining(" | "));
            return new Observation(Status.SCHEMA_REJECTED, input, Map.of(), message);
        }
        return bind(input);
    }

    private Observation bind(String input) {
        var receiver = Mockito.mock(method.getDeclaringClass());
        try {
            binding.invoke(receiver, input);
        } catch (RuntimeException e) {
            return new Observation(Status.BINDING_FAILED, input, Map.of(), e.toString());
        }
        var invocation = Mockito.mockingDetails(receiver).getInvocations().stream()
                .filter(call -> method.equals(call.getMethod()))
                .findFirst().orElseThrow(() -> new IllegalStateException("Receiver did not capture " + method));
        return new Observation(Status.BOUND, input, visibleArguments(invocation.getRawArguments()), "");
    }

    private Map<String, Object> visibleArguments(Object[] values) {
        var result = new LinkedHashMap<String, Object>();
        Parameter[] params = method.getParameters();
        for (int i = 0; i < params.length; i++) {
            String name = binding.wireName(params[i]);
            if (name != null) result.put(name, values[i]);
        }
        return result;
    }
}
