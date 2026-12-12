package io.github.connor2110.pipepractice.api.assistant;

import static io.github.connor2110.pipepractice.api.assistant.Schemas.tool;

import com.anthropic.models.messages.Tool;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The dates to be ready for (builder note 54): read them, propose dates to add (from words or a
 * calendar), and propose changing or removing one (DateChanges). They replace the one date the
 * settings tool used to set. The proposing tools are loose, like MoreTools', and DateChanges checks
 * every input itself.
 */
@Configuration
class DateTools {

    @Bean
    AssistantTool listDates(DateChanges dates) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return tool("list_dates", "The piper's dates to be ready for still to come (competitions, performances), "
                        + "soonest first, each with its id, name and day. The nearest is in charge: everything gets a "
                        + "play in the 14 days up to it.", Map.of());
            }

            @Override
            public Object run(Map<String, Object> input) {
                return dates.toCome(LocalDate.now(AssistantAllowance.UK)).stream()
                        .map(date -> Map.of("id", date.id(), "name", date.name(), "day", date.day().toString())).toList();
            }
        };
    }

    @Bean
    AssistantTool proposeDates(DateChanges dates) {
        Map<String, Object> date = Map.of("type", "object",
                "properties", Map.of(
                        "name", Map.of("type", "string", "description", "Its name as the piper or the file gives it"),
                        "day", Map.of("type", "string", "description", "YYYY-MM-DD"),
                        "sure", Map.of("type", "boolean", "description", "false when you can't tell it's a competition "
                                + "or performance to be ready for: it goes in unticked, for the piper to decide")),
                "required", List.of("name", "day", "sure"),
                "additionalProperties", false);
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_dates", "Proposes adding dates to be ready for, all in one card with a "
                        + "tick each: \"I've got the Worlds on 14 August\", or the events in a calendar. Never a date or "
                        + "name that isn't in the message or the file. Saves nothing: the piper confirms.",
                        Map.of("dates", Schemas.arrayOf(date, "The dates, soonest first")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<DateChanges.Asked> asked = (input.get("dates") instanceof List<?> list ? list : List.of()).stream()
                        .filter(Map.class::isInstance).map(Map.class::cast)
                        .map(one -> new DateChanges.Asked(one.get("name") instanceof String name ? name : null,
                                parse(one.get("day")), !Boolean.FALSE.equals(one.get("sure"))))
                        .toList();
                return dates.proposeDates(asked, LocalDate.now(AssistantAllowance.UK));
            }
        };
    }

    @Bean
    AssistantTool proposeDateChange(DateChanges dates) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Schemas.looseTool("propose_date_change", "Proposes changing one date to be ready for (its name, its "
                        + "day, or both), or removing it. Saves nothing: the piper confirms.",
                        Map.of("id", Map.of("type", "integer", "description", "The date's id (list_dates)"),
                                "name", Map.of("type", List.of("string", "null"), "description", "Its new name; null keeps it"),
                                "day", Map.of("type", List.of("string", "null"), "description", "Its new day, YYYY-MM-DD; "
                                        + "null keeps it"),
                                "remove", Map.of("type", "boolean", "description", "true to remove the date")));
            }

            @Override
            public Object run(Map<String, Object> input) {
                if (!(input.get("id") instanceof Number id)) {
                    throw new IllegalArgumentException("Give the date's id (list_dates)");
                }
                return dates.proposeChange(id.longValue(), input.get("name") instanceof String name ? name : null,
                        input.get("day") == null ? null : parse(input.get("day")), Boolean.TRUE.equals(input.get("remove")));
            }
        };
    }

    private static LocalDate parse(Object day) {
        if (!(day instanceof String text) || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.strip());
        } catch (java.time.format.DateTimeParseException wrong) {
            throw new IllegalArgumentException("Give each day as YYYY-MM-DD", wrong);
        }
    }
}
