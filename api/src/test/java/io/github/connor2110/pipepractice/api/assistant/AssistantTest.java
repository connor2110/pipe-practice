package io.github.connor2110.pipepractice.api.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.Tool;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import tools.jackson.databind.json.JsonMapper;

/** The assistant's loop, with Claude stood in for by scripted replies: no API, no cost. */
class AssistantTest {

    /** Claude's replies in order, and every request it was sent. */
    private static final class Scripted implements AssistantModel {
        final Deque<Message> replies = new ArrayDeque<>();
        final List<MessageCreateParams> requests = new ArrayList<>();

        @Override
        public Message send(MessageCreateParams params) {
            requests.add(params);
            return replies.removeFirst();
        }
    }

    private final Scripted claude = new Scripted();
    private final List<Map<String, Object>> echoed = new ArrayList<>();

    /** A made-up look-up: echoes its input back. */
    private final AssistantTool echo = new AssistantTool() {
        @Override
        public Tool definition() {
            return Schemas.tool("echo", "Echoes.", Map.of("word", Schemas.string("A word")));
        }

        @Override
        public Object run(Map<String, Object> input) {
            echoed.add(input);
            if ("bad".equals(input.get("word"))) {
                throw new IllegalArgumentException("Not that word");
            }
            if ("gone".equals(input.get("word"))) {
                throw new io.github.connor2110.pipepractice.api.NotFoundException("tune", 7);
            }
            if ("broken".equals(input.get("word"))) {
                throw new IllegalStateException("A bug");
            }
            return Map.of("said", input.get("word"));
        }
    };

    /** Proposes adding the one tune named, as propose_tunes would. */
    private final AssistantTool propose = new AssistantTool() {
        @Override
        public Tool definition() {
            return Schemas.tool("propose", "Proposes tunes.", Map.of("word", Schemas.string("A tune")));
        }

        @Override
        public Object run(Map<String, Object> input) {
            return new Proposals.Proposal(java.util.UUID.randomUUID(), "ADD_TUNES", new TuneImport(List.of(
                    new TuneImport.Tune(String.valueOf(input.get("word")), null, TuneImport.Source.UNKNOWN)), List.of()), null, null);
        }
    };

    /** Proposes tonight's length, as propose_tonight would. */
    private final AssistantTool tonight = new AssistantTool() {
        @Override
        public Tool definition() {
            return Schemas.tool("tonight", "Proposes tonight.", Map.of("minutes", Schemas.string("Minutes")));
        }

        @Override
        public Object run(Map<String, Object> input) {
            return new Proposals.Proposal(java.util.UUID.randomUUID(), "TONIGHT", null, null, null, null, null,
                    new TonightChanges.TonightAsk(Integer.valueOf(String.valueOf(input.get("minutes"))), null));
        }
    };

    private Assistant assistant(AssistantModel model) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        if (model != null) {
            beans.addBean("claude", model);
        }
        return new Assistant(beans.getBeanProvider(AssistantModel.class), List.of(echo, propose, tonight), JsonMapper.builder().build(),
                "claude-sonnet-5-5");
    }

    private static Message message(String stopReason, String content) {
        return message(stopReason, content, "");
    }

    /** With more usage fields, such as the prompt cache's, after the input and output tokens. */
    private static Message message(String stopReason, String content, String moreUsage) {
        try {
            return ObjectMappers.jsonMapper().readValue("""
                    {"id": "msg_made_up", "type": "message", "role": "assistant", "model": "claude-sonnet-5-5",
                     "content": %s, "stop_reason": "%s", "stop_sequence": null,
                     "usage": {"input_tokens": 100, "output_tokens": 20%s}}
                    """.formatted(content, stopReason, moreUsage), Message.class);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Message toolCall(String id, String name, String inputJson) {
        return message("tool_use", "[{\"type\": \"text\", \"text\": \"Looking.\"}, {\"type\": \"tool_use\", \"id\": \""
                + id + "\", \"name\": \"" + name + "\", \"input\": " + inputJson + "}]");
    }

    private static Message words(String text) {
        return message("end_turn", "[{\"type\": \"text\", \"text\": \"" + text + "\"}]");
    }

    private static JsonNode body(MessageCreateParams params) {
        return ObjectMappers.jsonMapper().valueToTree(params._body());
    }

    @Test
    void aToolCallIsRunAsBirlAndItsResultGoesBackUntilClaudeAnswers() {
        claude.replies.add(toolCall("toolu_1", "echo", "{\"word\": \"reel\"}"));
        claude.replies.add(words("You said reel."));

        Assistant.Reply reply = assistant(claude).answer(
                List.of(new Assistant.Turn("user", "Hello"), new Assistant.Turn("assistant", "Hi.")), "Say reel");

        assertThat(reply.text()).isEqualTo("You said reel.");
        assertThat(reply.stoppedEarly()).isFalse();
        assertThat(reply.usage()).isEqualTo(new Assistant.Usage(200, 40, 2));
        assertThat(echoed).containsExactly(Map.of("word", "reel"));

        JsonNode first = body(claude.requests.get(0));
        assertThat(first.get("model").asText()).isEqualTo("claude-sonnet-5-5");
        // The instructions, from their file, as one system block marked for the cache; then today's
        // date, not cached, so it changing leaves the cache alone; no import guide without a file;
        // and automatic caching for the rest.
        assertThat(first.get("system")).hasSize(2);
        assertThat(first.get("system").get(1).get("text").asText()).isEqualTo("Today is " + java.time.LocalDate
                .now(AssistantAllowance.UK).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM yyyy",
                        java.util.Locale.UK)) + ".");
        assertThat(first.get("system").get(1).has("cache_control")).isFalse();
        assertThat(first.get("system").get(0).get("text").asText()).isEqualTo(Assistant.SYSTEM).startsWith("You are the assistant inside Birl");
        assertThat(first.get("system").get(0).get("cache_control").get("type").asText()).isEqualTo("ephemeral");
        assertThat(first.get("cache_control").get("type").asText()).isEqualTo("ephemeral");
        assertThat(first.get("tools").get(0).get("name").asText()).isEqualTo("echo");
        assertThat(first.get("messages")).extracting(m -> m.get("role").asText()).containsExactly("user", "assistant", "user");

        // The second request: Claude's own turn as it came, then the result for its call.
        JsonNode second = body(claude.requests.get(1)).get("messages");
        assertThat(second).hasSize(5);
        assertThat(second.get(3).get("role").asText()).isEqualTo("assistant");
        JsonNode result = second.get(4).get("content").get(0);
        assertThat(result.get("type").asText()).isEqualTo("tool_result");
        assertThat(result.get("tool_use_id").asText()).isEqualTo("toolu_1");
        assertThat(result.get("content").asText()).isEqualTo("{\"said\":\"reel\"}");
    }

    @Test
    void aWrongInputOrAnUnknownToolIsAnErrorClaudeCanRead() {
        claude.replies.add(toolCall("toolu_1", "echo", "{\"word\": \"bad\"}"));
        claude.replies.add(toolCall("toolu_2", "delete_everything", "{}"));
        claude.replies.add(words("Sorry."));

        assistant(claude).answer(List.of(), "Go");

        JsonNode second = body(claude.requests.get(1)).get("messages");
        JsonNode bad = second.get(second.size() - 1).get("content").get(0);
        assertThat(bad.get("is_error").asBoolean()).isTrue();
        assertThat(bad.get("content").asText()).isEqualTo("Not that word");
        JsonNode third = body(claude.requests.get(2)).get("messages");
        JsonNode unknown = third.get(third.size() - 1).get("content").get(0);
        assertThat(unknown.get("is_error").asBoolean()).isTrue();
        assertThat(unknown.get("content").asText()).isEqualTo("There is no tool called delete_everything");
    }

    @Test
    void birlsOwnRefusalOrABugGoesBackToClaudeRatherThanEndingTheConversation() {
        claude.replies.add(toolCall("toolu_1", "echo", "{\"word\": \"gone\"}"));
        claude.replies.add(toolCall("toolu_2", "echo", "{\"word\": \"broken\"}"));
        claude.replies.add(words("Something went wrong."));

        Assistant.Reply reply = assistant(claude).answer(List.of(), "Go");

        assertThat(reply.text()).isEqualTo("Something went wrong.");
        JsonNode second = body(claude.requests.get(1)).get("messages");
        assertThat(second.get(second.size() - 1).get("content").get(0).get("content").asText()).isEqualTo("No tune with id 7");
        JsonNode third = body(claude.requests.get(2)).get("messages");
        JsonNode broken = third.get(third.size() - 1).get("content").get(0);
        assertThat(broken.get("is_error").asBoolean()).isTrue();
        assertThat(broken.get("content").asText()).isEqualTo("That didn't work: Birl hit a problem. Nothing was changed.");
    }

    @Test
    void itStopsAfterTheMostStepsAndSaysNothingChanged() {
        for (int i = 0; i < Assistant.MAX_STEPS; i++) {
            claude.replies.add(toolCall("toolu_" + i, "echo", "{\"word\": \"again\"}"));
        }

        Assistant.Reply reply = assistant(claude).answer(List.of(), "Go on and on");

        assertThat(reply.stoppedEarly()).isTrue();
        assertThat(reply.text()).contains("Nothing was changed");
        assertThat(claude.requests).hasSize(Assistant.MAX_STEPS);
    }

    @Test
    void aRefusalIsAPlainSentence() {
        claude.replies.add(message("refusal", "[]"));

        Assistant.Reply reply = assistant(claude).answer(List.of(), "Something else entirely");

        assertThat(reply.stoppedEarly()).isTrue();
        assertThat(reply.text()).contains("I can only help with Birl");
    }

    @Test
    void withNoKeyTheAssistantIsOff() {
        Assistant off = assistant(null);

        assertThat(off.enabled()).isFalse();
        assertThatIllegalStateException().isThrownBy(() -> off.answer(List.of(), "Hello"));
    }

    @Test
    void aFileBringsTheImportAndCalendarGuidesAfterTheCachedInstructionsAndCacheFiguresAreCounted() {
        claude.replies.add(message("end_turn", "[{\"type\": \"text\", \"text\": \"Found them.\"}]",
                ", \"cache_creation_input_tokens\": 3000, \"cache_read_input_tokens\": 0"));
        UploadedFile file = UploadedFile.read("tunes.txt", java.util.Base64.getEncoder().encodeToString(
                "Made-up Reel".getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        Assistant.Reply reply = assistant(claude).answer(List.of(), "Add these", file);

        JsonNode system = body(claude.requests.get(0)).get("system");
        assertThat(system).hasSize(4);
        assertThat(system.get(0).get("cache_control").get("type").asText()).isEqualTo("ephemeral");
        assertThat(system.get(1).get("text").asText()).startsWith("Today is ");
        assertThat(system.get(2).get("text").asText()).isEqualTo(Assistant.IMPORT_GUIDE)
                .startsWith("Adding tunes from a list the piper sent").contains("A bare 6/8 is a march").doesNotContain("[Gap");
        assertThat(system.get(2).has("cache_control")).isFalse();
        // Builder note 54: a file may be a calendar, so its guide goes with every file too.
        assertThat(system.get(3).get("text").asText()).isEqualTo(Assistant.CALENDAR_GUIDE)
                .startsWith("Adding dates from a calendar the piper sent").contains("RRULE").contains("sure false");
        assertThat(system.get(3).has("cache_control")).isFalse();
        assertThat(reply.usage()).isEqualTo(new Assistant.Usage(100, 20, 1, 3000, 0));
    }

    @Test
    void aSecondTuneProposalInOneMessageReplacesTheFirstSoThePiperSeesOne() {
        // As Haiku did in the model test: one tune proposed too early, then the whole list.
        claude.replies.add(toolCall("toolu_1", "propose", "{\"word\": \"Made-up Reel\"}"));
        claude.replies.add(toolCall("toolu_2", "propose", "{\"word\": \"Made-up Reel and Made-up Jig\"}"));
        claude.replies.add(words("I found 2 tunes."));

        Assistant.Reply reply = assistant(claude).answer(List.of(), "Add these");

        assertThat(reply.proposals()).hasSize(1);
        assertThat(reply.proposals().getFirst().tunes().tunes().getFirst().name()).isEqualTo("Made-up Reel and Made-up Jig");
        JsonNode second = body(claude.requests.get(2)).get("messages");
        assertThat(second.get(second.size() - 1).get("content").get(0).get("content").asText())
                .contains("It replaces your earlier tune proposal in this message, which the piper won't see.");
        JsonNode first = body(claude.requests.get(1)).get("messages");
        assertThat(first.get(first.size() - 1).get("content").get(0).get("content").asText())
                .doesNotContain("It replaces").contains("call propose_tunes again with the whole list");
    }

    @Test
    void aTuneProposalTellsTheModelTheCardsCountSoItsWordsMatchIt() {
        // The demo (11 Dec 2026): "I found 27 tunes" over a card adding 29, and a word about a call
        // that had failed. The result gives the card's figure and says not to mention failures.
        claude.replies.add(toolCall("toolu_1", "propose", "{\"word\": \"Made-up Reel\"}"));
        claude.replies.add(words("I found 1 tune."));

        assistant(claude).answer(List.of(), "Add this");

        JsonNode sent = body(claude.requests.get(1)).get("messages");
        assertThat(sent.get(sent.size() - 1).get("content").get(0).get("content").asText())
                .contains("The card adds 1 tune: give those figures, never your own count.")
                .contains("Don't mention a call that failed or a proposal this one replaced");
    }

    @Test
    void theSameProposalTwiceInOneMessageIsShownOnce() {
        // Builder note 49: the model test's log-night sent the same night twice, then "confirm only one".
        claude.replies.add(toolCall("toolu_1", "tonight", "{\"minutes\": \"20\"}"));
        claude.replies.add(toolCall("toolu_2", "tonight", "{\"minutes\": \"20\"}"));
        claude.replies.add(words("Tonight is 20 minutes."));

        Assistant.Reply reply = assistant(claude).answer(List.of(), "20 minutes tonight");

        assertThat(reply.proposals()).hasSize(1);
        JsonNode second = body(claude.requests.get(2)).get("messages");
        assertThat(second.get(second.size() - 1).get("content").get(0).get("content").asText())
                .contains("the same as a proposal you already sent in this message");
    }

    @Test
    void twoDifferentProposalsInOneMessageAreBothShown() {
        claude.replies.add(toolCall("toolu_1", "tonight", "{\"minutes\": \"20\"}"));
        claude.replies.add(toolCall("toolu_2", "tonight", "{\"minutes\": \"30\"}"));
        claude.replies.add(words("Two lengths."));

        assertThat(assistant(claude).answer(List.of(), "20 or 30").proposals()).hasSize(2);
    }
}
