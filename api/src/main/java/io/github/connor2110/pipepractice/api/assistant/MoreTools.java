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
 * More of what a piper can do (builder note 33): archive and restore, the plans' order,
 * settings, fixed sets and formats, each a proposal the piper confirms (PiperChanges). Descriptions are kept short: every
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

    @Bean
    AssistantTool proposeFixedSets(SetFormatChanges changes) {
        Map<String, Object> set = Map.of("type", "object",
                "properties", Map.of(
                        "setId", nullable("integer", "The set's id (list_fixed_sets) to change it; null for a new set"),
                        "name", Map.of("type", "string"),
                        "tuneIds", Map.of("type", "array", "items", Map.of("type", "integer"),
                                "description", "Its tunes' ids (list_tunes), in playing order"),
                        "inRotation", Map.of("type", "boolean", "description", "false for a paused set")),
                "required", List.of("setId", "name", "tuneIds", "inRotation"),
                "additionalProperties", false);
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_fixed_sets", "Proposes making or changing fixed sets (a medley or other tunes always "
                        + "played together, in order): each whole, as it should be afterwards. Saves nothing: the piper "
                        + "confirms. To remove one, use propose_archive.",
                        Map.of("sets", Schemas.arrayOf(set, "The sets to make or change")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> given = input.get("sets") instanceof List<?> list ? list : List.of();
                return changes.proposeSets(given.stream().filter(Map.class::isInstance).map(Map.class::cast)
                        .map(one -> new SetFormatChanges.SetEdit(
                                one.get("setId") instanceof Number id ? id.longValue() : null,
                                new io.github.connor2110.pipepractice.api.fixedset.FixedSetService.FixedSetRequest(
                                        String.valueOf(one.get("name")), ids(one.get("tuneIds")),
                                        !Boolean.FALSE.equals(one.get("inRotation"))),
                                null))
                        .toList());
            }
        };
    }

    @Bean
    AssistantTool proposeFormats(SetFormatChanges changes) {
        Map<String, Object> format = Map.of("type", "object",
                "properties", Map.of(
                        "formatId", nullable("integer", "One of the piper's own formats' id (list_formats) to change it; "
                                + "null for a new format"),
                        "name", Map.of("type", "string"),
                        "slots", Map.of("type", "array", "items", Map.of("type", "string", "enum",
                                Arrays.stream(TuneType.values()).map(Enum::name).toList()),
                                "description", "Its tune types, in playing order")),
                "required", List.of("formatId", "name", "slots"),
                "additionalProperties", false);
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_formats", "Proposes making or changing the piper's own formats (an order of tune "
                        + "types, such as a 2/4 march, strathspey and reel): each whole. The built-in formats can't be "
                        + "changed. Saves nothing: the piper confirms. To remove one, use propose_archive.",
                        Map.of("formats", Schemas.arrayOf(format, "The formats to make or change")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> given = input.get("formats") instanceof List<?> list ? list : List.of();
                return changes.proposeFormats(given.stream().filter(Map.class::isInstance).map(Map.class::cast)
                        .map(one -> new SetFormatChanges.FormatEdit(
                                one.get("formatId") instanceof Number id ? id.longValue() : null,
                                new io.github.connor2110.pipepractice.api.format.FormatService.FormatRequest(
                                        String.valueOf(one.get("name")),
                                        (one.get("slots") instanceof List<?> slots ? slots : List.of()).stream()
                                                .map(slot -> TuneType.valueOf(String.valueOf(slot))).toList()),
                                null))
                        .toList());
            }
        };
    }

    @Bean
    AssistantTool getNight(LogChanges log) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("get_night", "What the piper logged on one date: each item's tunes (ids and "
                        + "names) and whether each was played. Only when the piper asks about or wants to correct that "
                        + "night: never to browse their log.", Map.of("date", Schemas.string("YYYY-MM-DD")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                return log.night(parse(String.valueOf(input.get("date"))));
            }
        };
    }

    @Bean
    AssistantTool proposeLog(LogChanges log) {
        Map<String, Object> tune = Map.of("type", "object",
                "properties", Map.of("tuneId", Map.of("type", "integer"), "played", Map.of("type", "boolean")),
                "required", List.of("tuneId", "played"), "additionalProperties", false);
        Map<String, Object> item = Map.of("type", "object",
                "properties", Map.of(
                        "fixedSetId", nullable("integer", "The set's id when the tunes were a fixed set; else null"),
                        "tunes", Schemas.arrayOf(tune, "Its tunes (ids from list_tunes), in the order played")),
                "required", List.of("fixedSetId", "tunes"), "additionalProperties", false);
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_log", "Proposes logging a night's practice the piper tells you about "
                        + "(sessionId null, with its date), or correcting one night (its sessionId from get_night, with "
                        + "all its items as they should be). Each item is one tune, or a fixed set's tunes. Saves "
                        + "nothing: the piper confirms.",
                        Map.of("sessionId", nullable("integer", "The night to correct; null to log a new one"),
                                "date", Schemas.string("YYYY-MM-DD: the night to log (ignored when correcting)"),
                                "items", Schemas.arrayOf(item, "Everything played or meant to be played, in order")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                String date = input.get("date") instanceof String text && !text.isBlank() ? text : null;
                return log.propose(input.get("sessionId") instanceof Number id ? id.longValue() : null,
                        date == null ? null : parse(date), LogChanges.items(input.get("items")),
                        LocalDate.now(AssistantAllowance.UK));
            }
        };
    }

    @Bean
    AssistantTool proposeTonight(TonightChanges tonight) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_tonight", "Proposes tonight's session: a length and a plan. Birl's "
                        + "engine chooses the tunes; you never name them. The piper sees them and opens it in Tonight, "
                        + "where they can swap a tune themselves.",
                        Map.of("minutes", nullable("integer", "Tonight's length; null for the usual one"),
                                "planId", nullable("integer", "A plan (list_plans) to play tonight; null for the next "
                                        + "in the rotation")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                return tonight.propose(input.get("minutes") instanceof Number minutes ? minutes.intValue() : null,
                        input.get("planId") instanceof Number id ? id.longValue() : null, LocalDate.now(AssistantAllowance.UK));
            }
        };
    }

    private static List<Long> ids(Object given) {
        return (given instanceof List<?> list ? list : List.of()).stream().filter(Number.class::isInstance)
                .map(id -> ((Number) id).longValue()).toList();
    }

    private static LocalDate parse(String date) {
        try {
            return LocalDate.parse(date);
        } catch (java.time.format.DateTimeParseException wrong) {
            throw new IllegalArgumentException("Give the date as YYYY-MM-DD", wrong);
        }
    }
}
