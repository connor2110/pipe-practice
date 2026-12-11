package io.github.connor2110.pipepractice.api.assistant;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The changes the assistant can propose (DESIGN.md: every change is confirmed). A proposal saves
 * nothing of the piper's: the app shows it, and only the piper's yes makes it (Proposals.apply).
 */
@Configuration
class ProposeTools {

    @Bean
    AssistantTool proposeRotation(Proposals proposals) {
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Tool.builder()
                        .name("propose_rotation")
                        .description("Proposes pausing (inRotation false) or unpausing (inRotation true) some of the "
                                + "piper's tunes, by their ids from list_tunes. A paused tune stays in the repertoire, "
                                + "but Birl doesn't bring it up until it's unpaused. Saves nothing: the piper sees "
                                + "the tunes named and confirms. Pausing has no end date: if asked to pause until a "
                                + "date, say you can't set a date to unpause them. Returns what the piper will see.")
                        .inputSchema(Tool.InputSchema.builder()
                                .properties(Tool.InputSchema.Properties.builder()
                                        .putAdditionalProperty("tuneIds", JsonValue.from(Map.of("type", "array",
                                                "items", Map.of("type", "integer"),
                                                "description", "The tunes' ids, from list_tunes")))
                                        .putAdditionalProperty("inRotation", JsonValue.from(Map.of("type", "boolean",
                                                "description", "false to pause them, true to unpause them")))
                                        .build())
                                .required(List.of("tuneIds", "inRotation"))
                                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                                .build())
                        .strict(true)
                        .build();
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> given = input.get("tuneIds") instanceof List<?> list ? list : List.of();
                List<Long> ids = given.stream().filter(Number.class::isInstance).map(id -> ((Number) id).longValue()).toList();
                return proposals.proposeRotation(ids, Boolean.TRUE.equals(input.get("inRotation")));
            }
        };
    }

    @Bean
    AssistantTool proposeTuneChanges(Proposals proposals) {
        List<String> types = Arrays.stream(TuneType.values()).map(Enum::name).toList();
        Map<String, Object> change = Map.of(
                "type", "object",
                "properties", Map.of(
                        "tuneId", Map.of("type", "integer", "description", "The tune's id, from list_tunes"),
                        "name", Map.of("type", "string", "description", "Its new name, or empty to keep it"),
                        "type", Map.of("type", "string", "enum", types, "description", "Its type, new or as it is")),
                "required", List.of("tuneId", "name", "type"),
                "additionalProperties", false);
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Tool.builder()
                        .name("propose_tune_changes")
                        .description("Proposes changing the name or type of tunes the piper already has (ids from "
                                + "list_tunes), such as \"Skye and Ferniegair are jigs\". Saves nothing: the piper sees "
                                + "each before and after and confirms. The piper's word is final, over the catalogue. "
                                + "Returns what the piper will see.")
                        .inputSchema(Tool.InputSchema.builder()
                                .properties(Tool.InputSchema.Properties.builder()
                                        .putAdditionalProperty("changes", JsonValue.from(Map.of("type", "array",
                                                "items", change, "description", "One per tune to change")))
                                        .build())
                                .required(List.of("changes"))
                                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                                .build())
                        .strict(true)
                        .build();
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> given = input.get("changes") instanceof List<?> list ? list : List.of();
                List<Proposals.TuneChange> changes = given.stream()
                        .filter(Map.class::isInstance)
                        .map(Map.class::cast)
                        .map(item -> new Proposals.TuneChange(item.get("tuneId") instanceof Number id ? id.longValue() : -1,
                                null, null, item.get("name") == null ? null : String.valueOf(item.get("name")),
                                item.get("type") == null ? null : TuneType.valueOf(String.valueOf(item.get("type"))), null))
                        .toList();
                return proposals.proposeTuneChanges(changes);
            }
        };
    }

    @Bean
    AssistantTool proposeTunes(Proposals proposals) {
        List<String> types = new ArrayList<>(Arrays.stream(TuneType.values()).map(Enum::name).toList());
        types.add("UNKNOWN");
        Map<String, Object> tune = Map.of(
                "type", "object",
                "properties", Map.of(
                        "name", Map.of("type", "string", "description", "The tune's name as the list writes it"),
                        "type", Map.of("type", "string", "enum", types, "description",
                                "Its type, only if the piper gives it: in their list (a heading such as \"Reels\", or "
                                        + "a word beside the name) or in what they've told you (\"It's a hornpipe\"); "
                                        + "otherwise UNKNOWN. Never a guess."),
                        "typeFromList", Map.of("type", "boolean", "description",
                                "True when the piper's list gives this tune's type (a heading, a column, a word by "
                                        + "the name)"),
                        "typeFromPiper", Map.of("type", "boolean", "description",
                                "True when the piper told you this tune's type in the chat. Final: it wins over "
                                        + "Birl's catalogue")),
                "required", List.of("name", "type", "typeFromList", "typeFromPiper"),
                "additionalProperties", false);
        return new AssistantTool() {
            @Override
            public Tool definition() {
                return Tool.builder()
                        .name("propose_tunes")
                        .description("Proposes adding tunes to the piper's repertoire, from a list they sent. "
                                + "Saves nothing: the piper sees the proposal and confirms it. Birl places each "
                                + "name in its catalogue itself (spelling and type), leaves out tunes the piper "
                                + "already has, and marks any it can't place for the piper to choose a type. "
                                + "Give every tune in the list once, as written; leave out headings, composers, "
                                + "notes and anything that isn't a tune name. Returns what the piper will see.")
                        .inputSchema(Tool.InputSchema.builder()
                                .properties(Tool.InputSchema.Properties.builder()
                                        .putAdditionalProperty("tunes", JsonValue.from(Map.of(
                                                "type", "array", "items", tune,
                                                "description", "Every tune in the list, at most " + Proposals.MAX_TUNES)))
                                        .build())
                                .required(List.of("tunes"))
                                .putAdditionalProperty("additionalProperties", JsonValue.from(false))
                                .build())
                        .strict(true)
                        .build();
            }

            @Override
            public Object run(Map<String, Object> input) {
                List<?> given = input.get("tunes") instanceof List<?> list ? list : List.of();
                List<Proposals.Read> read = given.stream()
                        .filter(Map.class::isInstance)
                        .map(Map.class::cast)
                        .map(item -> new Proposals.Read(String.valueOf(item.get("name")),
                                item.get("type") == null ? null : String.valueOf(item.get("type")),
                                Boolean.TRUE.equals(item.get("typeFromList")), Boolean.TRUE.equals(item.get("typeFromPiper"))))
                        .toList();
                return proposals.proposeTunes(read);
            }
        };
    }
}
