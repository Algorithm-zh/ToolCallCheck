package dev.toolcallcheck;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import static dev.toolcallcheck.ExplorationReport.Kind;
import static dev.toolcallcheck.ExplorationReport.Trial;
import static dev.toolcallcheck.ScanReport.Request;
import static dev.toolcallcheck.ToolCallCheck.Status.BOUND;

/** Every trial starts from the same object, including both sides of a numeric comparison. */
final class InputExplorer {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;
    private final ToolCallCheck tool;
    private final ObjectNode seed;
    private final int limit;
    private final List<Trial> trials = new ArrayList<>();
    private boolean truncated;

    InputExplorer(ToolCallCheck tool, ObjectNode seed, int limit) {
        this.tool = tool;
        this.seed = seed;
        this.limit = limit;
    }

    ExplorationReport run(String name) {
        visit(JsonPointer.empty(), seed);
        return new ExplorationReport(name, tool.inputSchema(), seed.toString(), trials, truncated);
    }

    private boolean available() {
        if (trials.size() >= limit) truncated = true;
        return !truncated;
    }

    private void visit(JsonPointer path, JsonNode node) {
        if (truncated) return;
        if (!path.matches() && !node.isNull()) {
            if (!available()) return;
            single(Kind.EXPLICIT_NULL, List.of(path.toString()), replace(path, NODES.nullNode()));
        }
        if (node.isObject()) {
            visitObject(path, node);
        } else if (node.isArray() && !node.isEmpty()) {
            if (!available()) return;
            single(Kind.EMPTY_ARRAY, List.of(path.toString()), replace(path, NODES.arrayNode()));
            for (int i = 0; i < node.size() && !truncated; i++) {
                visit(path.appendIndex(i), node.get(i));
            }
        } else if (node.isNumber()) {
            numbers(path);
        }
    }

    private void visitObject(JsonPointer parent, JsonNode object) {
        var names = object.properties().stream().map(e -> e.getKey()).sorted().toList();
        var removable = new ArrayList<String>();
        for (String name : names) {
            if (!available()) return;
            var trial = seed.deepCopy();
            ((ObjectNode) trial.at(parent)).remove(name);
            var status = single(Kind.OMIT, List.of(parent.appendProperty(name).toString()), trial);
            if (status == BOUND) removable.add(name);
        }
        for (String name : names) {
            visit(parent.appendProperty(name), object.get(name));
            if (truncated) return;
        }
        // Only combine siblings whose independent omissions reached the Java receiver.
        for (int i = 0; i < removable.size(); i++) {
            for (int j = i + 1; j < removable.size(); j++) {
                if (!available()) return;
                var trial = seed.deepCopy();
                var pair = List.of(removable.get(i), removable.get(j));
                ((ObjectNode) trial.at(parent)).remove(pair);
                single(Kind.OMIT_PAIR, pair.stream().map(k -> parent.appendProperty(k).toString()).toList(), trial);
            }
        }
    }

    private ToolCallCheck.Status single(Kind kind, List<String> paths, ObjectNode input) {
        var observation = tool.probe(input.toString());
        trials.add(new Trial(kind, paths, List.of(Request.from(observation)), false));
        return observation.status();
    }

    private ObjectNode replace(JsonPointer path, JsonNode value) {
        var copy = seed.deepCopy();
        var container = copy.at(path.head());
        var key = path.last();
        if (container instanceof ArrayNode array) array.set(key.getMatchingIndex(), value);
        else ((ObjectNode) container).set(key.getMatchingProperty(), value);
        return copy;
    }

    private void numbers(JsonPointer path) {
        // Adjacent integers around signed int/long limits and float/double precision transitions.
        for (int bits : new int[]{31, 53, 24, 63}) {
            boolean signedInteger = bits == 31 || bits == 63;
            BigInteger power = BigInteger.ONE.shiftLeft(bits);
            for (int sign : new int[]{1, -1}) {
                if (!available()) return;
                BigInteger edge = sign < 0 ? power.negate() : signedInteger ? power.subtract(BigInteger.ONE) : power;
                BigInteger beyond = edge.add(BigInteger.valueOf(sign));
                var a = tool.probe(replace(path, NODES.numberNode(edge)).toString());
                var b = tool.probe(replace(path, NODES.numberNode(beyond)).toString());
                boolean collision = new ToolCallCheck.Comparison(a, b).verdict() == ToolCallCheck.Verdict.COLLISION;
                trials.add(new Trial(Kind.NUMBER_PAIR, List.of(path.toString()),
                        List.of(Request.from(a), Request.from(b)), collision));
            }
        }
    }
}
