package io.github.connor2110.pipepractice.api.assistant;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import java.util.List;
import java.util.Map;

/** Small helpers for writing tools' JSON schemas. */
final class Schemas {

    private Schemas() {
    }

    /** A tool: its name, what it's for, and its properties (name to schema), all required. */
    static Tool tool(String name, String description, Map<String, Object> properties) {
        Tool.InputSchema.Properties.Builder props = Tool.InputSchema.Properties.builder();
        properties.forEach((property, schema) -> props.putAdditionalProperty(property, JsonValue.from(schema)));
        return Tool.builder()
                .name(name)
                .description(description)
                .inputSchema(Tool.InputSchema.builder()
                        .properties(props.build())
                        .required(List.copyOf(properties.keySet()))
                        .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                        .build())
                .strict(true)
                .build();
    }

    /**
     * A tool as {@link #tool}, but not strict: Claude isn't held to its schema while writing the
     * input, and Birl's own code checks it, as it does every tool's. The API compiles every strict
     * tool's schema into one grammar, and refuses a request whose grammar is too large (8 Dec
     * 2026, after builder note 33's tools: "The compiled grammar is too large"), so tools added
     * since are loose.
     */
    static Tool looseTool(String name, String description, Map<String, Object> properties) {
        return tool(name, description, properties).toBuilder().strict(false).build();
    }

    static Map<String, Object> string(String description) {
        return Map.of("type", "string", "description", description);
    }

    static Map<String, Object> arrayOf(Map<String, Object> items, String description) {
        return Map.of("type", "array", "items", items, "description", description);
    }
}
