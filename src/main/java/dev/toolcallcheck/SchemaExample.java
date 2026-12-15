package dev.toolcallcheck;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

/** A deterministic candidate for Spring AI's common schema shapes. The validator decides validity. */
final class SchemaExample {
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    private SchemaExample() {}

    static JsonNode generate(JsonNode schema) {
        return generate(schema, 0);
    }

    private static JsonNode generate(JsonNode schema, int depth) {
        if (depth > 12) throw new IllegalArgumentException("Schema nesting exceeds 12 levels");
        if (schema.has("const")) return schema.get("const");
        if (schema.has("enum") && schema.get("enum").has(0)) return schema.get("enum").get(0);
        if (schema.has("default")) return schema.get("default");
        if (schema.has("examples") && schema.get("examples").has(0)) return schema.get("examples").get(0);
        // The nullable override wraps the original schema followed by {"type":"null"}.
        var alternatives = schema.path("anyOf");
        if (alternatives.isArray() && alternatives.size() == 2
                && "null".equals(alternatives.get(1).path("type").asText())) {
            return generate(alternatives.get(0), depth + 1);
        }
        return switch (schema.path("type").asText()) {
            case "string" -> NODES.textNode("sample");
            case "boolean" -> NODES.booleanNode(false);
            case "number", "integer" -> NODES.numberNode(1);
            case "null" -> NODES.nullNode();
            case "array" -> NODES.arrayNode().add(generate(schema.path("items"), depth + 1));
            case "object" -> {
                var object = NODES.objectNode();
                schema.path("properties").fields().forEachRemaining(entry ->
                        object.set(entry.getKey(), generate(entry.getValue(), depth + 1)));
                yield object;
            }
            default -> throw new IllegalArgumentException("No automatic example for schema keys " + schema.properties()
                    .stream().map(java.util.Map.Entry::getKey).toList());
        };
    }
}
