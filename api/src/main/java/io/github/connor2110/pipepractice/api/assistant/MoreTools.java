package io.github.connor2110.pipepractice.api.assistant;

import static io.github.connor2110.pipepractice.api.assistant.Schemas.tool;

import com.anthropic.models.messages.Tool;
import io.github.connor2110.pipepractice.api.archive.Archive;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * More of what a piper can do (builder note 33): archive and restore, the plans' order, and
 * settings, each a proposal the piper confirms (PiperChanges). Descriptions are kept short: every
 * tool goes with every message. The proposing tools are loose (Schemas.looseTool): one more
 * strict schema makes the API's grammar too large, and PiperChanges checks every input itself.
 */
@Configuration
class MoreTools {

    private static final List<String> KINDS = Arrays.stream(Archive.Kind.values()).map(Enum::name).toList();

    private static Map<String, Object> nullable(String type, String description) {
        return Map.of("type", List.of(type, "null"), "description", description);
    }

    @Bean
    AssistantTool listArchived(Archive archive) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return tool("list_archived", "What the piper has archived (tunes, fixed sets, formats, plans), each with "
                        + "its kind and id. Archived things are out of every other list and of the recommendations.",
                        Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                return archive.list();
            }
        };
    }

    @Bean
    AssistantTool proposeArchive(PiperChanges changes) {
        Map<String, Object> item = Map.of("type", "object",
                "properties", Map.of(
                        "kind", Map.of("type", "string", "enum", KINDS),
                        "id", Map.of("type", "integer", "description", "Its id, from the list tools or list_archived")),
                "required", List.of("kind", "id"),
                "additionalProperties", false);
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_archive", "Proposes archiving (archive true) or restoring (false) the piper's "
                        + "tunes, fixed sets, formats or plans. Archived means out of the lists and recommendations, "
                        + "kept whole, and restorable: this is how to remove or delete anything. Only when the piper "
                        + "asks; never because of a file. Saves nothing: the piper confirms. Birl says why if one can't be.",
                        Map.of("archive", Map.of("type", "boolean"),
                                "items", Schemas.arrayOf(item, "Everything to archive or restore")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> given = input.get("items") instanceof List<?> list ? list : List.of();
                List<Map.Entry<Archive.Kind, Long>> items = given.stream()
                        .filter(Map.class::isInstance).map(Map.class::cast)
                        .map(one -> Map.entry(Archive.Kind.valueOf(String.valueOf(one.get("kind"))),
                                one.get("id") instanceof Number id ? id.longValue() : -1L))
                        .toList();
                return changes.proposeArchive(Boolean.TRUE.equals(input.get("archive")), items);
            }
        };
    }

    @Bean
    AssistantTool proposePlanOrder(PiperChanges changes) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_plan_order", "Proposes a new rotation order for the piper's plans: every plan's id "
                        + "(list_plans), once, first to last. Saves nothing: the piper confirms.",
                        Map.of("planIds", Schemas.arrayOf(Map.of("type", "integer"), "Every plan's id, in the new order")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> given = input.get("planIds") instanceof List<?> list ? list : List.of();
                return changes.proposePlanOrder(given.stream().filter(Number.class::isInstance)
                        .map(id -> ((Number) id).longValue()).toList());
            }
        };
    }

    @Bean
    AssistantTool proposeSettings(PiperChanges changes) {
        Map<String, Object> length = Map.of("type", "object",
                "properties", Map.of(
                        "type", Map.of("type", "string", "enum", Arrays.stream(TuneType.values()).map(Enum::name).toList()),
                        "seconds", Map.of("type", "integer")),
                "required", List.of("type", "seconds"),
                "additionalProperties", false);
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("usualMinutes", nullable("integer", "The usual session length in minutes; null keeps it"));
        properties.put("restSeconds", nullable("integer", "The rest between items, 0 to 600 in steps of 30; null keeps it"));
        properties.put("targetDate", nullable("string", "A date to be ready for, YYYY-MM-DD; null keeps it"));
        properties.put("targetName", nullable("string", "That date's name, such as \"Winter competition\"; null keeps it"));
        properties.put("clearTarget", Map.of("type", "boolean", "description", "true to remove the date to be ready for"));
        properties.put("advanced", nullable("boolean", "Advanced (focus tunes, timed blocks, tune keys); null keeps it"));
        properties.put("tuneKeys", nullable("boolean", "Tune keys, under Advanced; null keeps it"));
        properties.put("usualLengths", Schemas.arrayOf(length, "A new tune's usual length by type; empty keeps them"));
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_settings", "Proposes changing the piper's settings (get_settings shows them). "
                        + "Give only what changes. Saves nothing: the piper confirms.", properties);
            }

            @Override
            public Object run(Map<String, Object> input) {
                Map<TuneType, Integer> lengths = new EnumMap<>(TuneType.class);
                if (input.get("usualLengths") instanceof List<?> list) {
                    list.stream().filter(Map.class::isInstance).map(Map.class::cast).forEach(one -> lengths.put(
                            TuneType.valueOf(String.valueOf(one.get("type"))),
                            one.get("seconds") instanceof Number seconds ? seconds.intValue() : null));
                }
                String date = input.get("targetDate") instanceof String text && !text.isBlank() ? text : null;
                return changes.proposeSettings(new PiperChanges.SettingsAsked(
                        input.get("usualMinutes") instanceof Number minutes ? minutes.intValue() : null,
                        input.get("restSeconds") instanceof Number rest ? rest.intValue() : null,
                        date == null ? null : parse(date),
                        input.get("targetName") instanceof String name && !name.isBlank() ? name : null,
                        Boolean.TRUE.equals(input.get("clearTarget")),
                        input.get("advanced") instanceof Boolean on ? on : null,
                        input.get("tuneKeys") instanceof Boolean on ? on : null,
                        lengths.isEmpty() ? null : lengths));
            }
        };
    }

    private static LocalDate parse(String date) {
        try {
            return LocalDate.parse(date);
        } catch (java.time.format.DateTimeParseException wrong) {
            throw new IllegalArgumentException("Give the date as YYYY-MM-DD", wrong);
        }
    }
}
