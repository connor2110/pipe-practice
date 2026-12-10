package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Pausing and unpausing tunes through the assistant (DESIGN.md, "A change that needs a yes"), and
 * what it can say about when tunes were last played, with Claude stood in for. All data is made up.
 */
@DatabaseTest
class AssistantRotationDatabaseTest {

    /** The stand-in's turns, in order: each a content array; tool_use ones stop for tools. */
    static final Deque<String> SCRIPT = new ArrayDeque<>();
    static final List<MessageCreateParams> SENT = new ArrayList<>();

    @TestConfiguration
    static class StandIn {
        @Bean
        @Primary
        AssistantModel standInClaude() {
            return params -> {
                SENT.add(params);
                String content = SCRIPT.removeFirst();
                try {
                    return ObjectMappers.jsonMapper().readValue("""
                            {"id": "msg_made_up", "type": "message", "role": "assistant", "model": "claude-sonnet-5-5",
                             "content": %s, "stop_reason": "%s", "stop_sequence": null,
                             "usage": {"input_tokens": 400, "output_tokens": 60}}
                            """.formatted(content, content.contains("tool_use") ? "tool_use" : "end_turn"), Message.class);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long reel;
    private long jig;
    private long hornpipe;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
        SCRIPT.clear();
        SENT.clear();
        reel = add("Made-up Reel", "REEL");
        jig = add("Made-up Jig", "JIG_6_8");
        hornpipe = add("Made-up Hornpipe", "HORNPIPE");
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private long add(String name, String type) {
        var added = post("/tunes", "{\"name\": \"" + name + "\", \"type\": \"" + type + "\"}");
        return Long.parseLong(added.getResponse().getHeader("Location").replaceAll(".*/", ""));
    }

    private static String call(String name, String input) {
        return "[{\"type\": \"tool_use\", \"id\": \"toolu_1\", \"name\": \"" + name + "\", \"input\": " + input + "}]";
    }

    private static String words(String text) {
        return "[{\"type\": \"text\", \"text\": \"" + text + "\"}]";
    }

    private static String id(MvcTestResult reply) throws Exception {
        return reply.getResponse().getContentAsString().replaceAll("(?s).*\"id\":\"([0-9a-f-]{36})\".*", "$1");
    }

    private List<String> paused() {
        return jdbc.queryForList("SELECT name FROM tune WHERE NOT in_rotation ORDER BY id", String.class);
    }

    @Test
    void pausingIsProposedNamingTheTunesAndHappensOnlyOnAYesAndUndoUnpauses() throws Exception {
        SCRIPT.add(call("propose_rotation", "{\"tuneIds\": [%d, %d], \"inRotation\": false}".formatted(reel, jig)));
        SCRIPT.add(words("I'll pause Made-up Reel and Made-up Jig. I can't set a date to unpause them."));

        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"Pause my reel and jig\"}");

        assertThat(reply).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"proposals": [{"kind": "SET_ROTATION", "tunes": null, "plan": null, "rotation": {"inRotation": false,
                  "tunes": [{"name": "Made-up Reel"}, {"name": "Made-up Jig"}], "alreadySo": []}}]}""");
        assertThat(paused()).isEmpty();

        String proposal = id(reply);
        assertThat(post("/assistant/proposals/" + proposal + "/apply", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Paused 2 tunes.");
        assertThat(paused()).containsExactly("Made-up Reel", "Made-up Jig");
        // Pausing changes nothing else about the tune.
        assertThat(jdbc.queryForObject("SELECT type FROM tune WHERE id = ?", String.class, reel)).isEqualTo("REEL");

        assertThat(post("/assistant/proposals/" + proposal + "/undo", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Put 2 tunes back in rotation.");
        assertThat(paused()).isEmpty();
    }

    @Test
    void undoLeavesATuneThePiperHasUnpausedAgainSince() throws Exception {
        SCRIPT.add(call("propose_rotation", "{\"tuneIds\": [%d, %d], \"inRotation\": false}".formatted(reel, jig)));
        SCRIPT.add(words("Pausing two."));
        String proposal = id(post("/assistant/messages", "{\"history\": [], \"message\": \"Pause these\"}"));
        post("/assistant/proposals/" + proposal + "/apply", "{}");
        // Then the piper puts the jig back in rotation on Repertoire themselves: theirs now.
        jdbc.update("UPDATE tune SET in_rotation = TRUE WHERE id = ?", jig);

        assertThat(post("/assistant/proposals/" + proposal + "/undo", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Put 1 tune back in rotation. 1 left as it is, as you've changed it since.");
        assertThat(paused()).isEmpty();
    }

    @Test
    void aTuneAlreadyThatWayIsNamedAndOneThatIsntThePipersGoesBackToClaude() {
        jdbc.update("UPDATE tune SET in_rotation = FALSE WHERE id = ?", hornpipe);
        SCRIPT.add(call("propose_rotation", "{\"tuneIds\": [999999], \"inRotation\": false}"));
        SCRIPT.add(call("propose_rotation", "{\"tuneIds\": [%d, %d], \"inRotation\": false}".formatted(reel, hornpipe)));
        SCRIPT.add(words("Done."));

        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"Pause the reel and hornpipe\"}");

        assertThat(reply).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"proposals": [{"rotation": {"tunes": [{"name": "Made-up Reel"}], "alreadySo": ["Made-up Hornpipe"]}}]}""");
        JsonNode bad = ObjectMappers.jsonMapper().valueToTree(SENT.get(1)._body()).get("messages");
        JsonNode result = bad.get(bad.size() - 1).get("content").get(0);
        assertThat(result.get("is_error").asBoolean()).isTrue();
        assertThat(result.get("content").asText()).isEqualTo("No tune with id 999999 (see list_tunes)");
    }

    @Test
    void lastPlayedGivesEachTunesPlaysInTheLast4WeeksItsLastDateAndToday() {
        LocalDate today = LocalDate.now(ZoneId.of("Europe/London"));
        // Played twice: 40 days ago, outside the 4 weeks, and 3 days ago. The hornpipe is paused.
        for (LocalDate date : List.of(today.minusDays(40), today.minusDays(3))) {
            post("/sessions", """
                    {"date": "%s", "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}""".formatted(date, reel));
        }
        jdbc.update("UPDATE tune SET in_rotation = FALSE WHERE id = ?", hornpipe);
        SCRIPT.add(call("list_last_played", "{}"));
        SCRIPT.add(words("You haven't played your jig or hornpipe yet."));

        assertThat(post("/assistant/messages", "{\"history\": [], \"message\": \"What haven't I played lately?\"}"))
                .hasStatusOk();

        JsonNode result = ObjectMappers.jsonMapper().valueToTree(SENT.getLast()._body()).get("messages");
        String text = result.get(result.size() - 1).get("content").get(0).get("content").asText();
        assertThat(text).contains("\"today\":\"" + today + "\"",
                "\"name\":\"Made-up Reel\",\"type\":\"REEL\",\"inRotation\":true,\"playsLast4Weeks\":1,\"lastPlayed\":\""
                        + today.minusDays(3) + "\"",
                "\"name\":\"Made-up Jig\",\"type\":\"JIG_6_8\",\"inRotation\":true,\"playsLast4Weeks\":0,\"lastPlayed\":null",
                "\"name\":\"Made-up Hornpipe\",\"type\":\"HORNPIPE\",\"inRotation\":false");
    }
}
