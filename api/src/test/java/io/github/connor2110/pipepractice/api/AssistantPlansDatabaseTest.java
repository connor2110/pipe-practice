package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Plans on request through the assistant (DESIGN.md, "Plan preview"), with Claude stood in for:
 * a plan is checked as the Plans screen checks one before it's proposed, saved only on the
 * piper's yes, and Undo takes it back. All data is made up.
 */
@DatabaseTest
class AssistantPlansDatabaseTest {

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

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
        SCRIPT.clear();
        SENT.clear();
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private static String call(String id, String name, String input) {
        return "[{\"type\": \"tool_use\", \"id\": \"" + id + "\", \"name\": \"" + name + "\", \"input\": " + input + "}]";
    }

    private static String words(String text) {
        return "[{\"type\": \"text\", \"text\": \"" + text + "\"}]";
    }

    /** The result the stand-in was sent for its last tool call. */
    private static JsonNode lastResult() {
        JsonNode messages = ObjectMappers.jsonMapper().valueToTree(SENT.getLast()._body()).get("messages");
        return messages.get(messages.size() - 1).get("content").get(0);
    }

    private static String id(MvcTestResult reply) throws Exception {
        return reply.getResponse().getContentAsString().replaceAll("(?s).*\"id\":\"([0-9a-f-]{36})\".*", "$1");
    }

    private List<String> plans() {
        return jdbc.queryForList("SELECT name || ' ' || rotation_order FROM session_plan ORDER BY rotation_order", String.class);
    }

    @Test
    void aPlanIsCheckedLikeTheScreensThenProposedThenSavedOnlyOnYesAndUndoTakesItOut() throws Exception {
        post("/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}");
        // First a plan that wouldn't save (no such format), then one that would.
        SCRIPT.add(call("toolu_1", "get_settings", "{}"));
        SCRIPT.add(call("toolu_2", "propose_plan",
                "{\"name\": \"MSR focus\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"polka\", \"count\": 2}]}"));
        SCRIPT.add(call("toolu_3", "propose_plan", """
                {"name": "MSR focus", "blocks": [{"kind": "TIMED", "label": "Warm-up", "minutes": 5},
                 {"kind": "TYPE", "type": "MARCH_3_4", "size": 3}, {"kind": "FORMAT", "format": "msr", "count": 3}]}"""));
        SCRIPT.add(words("Here's a 45-minute plan with an MSR focus."));

        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"A 45-minute plan with an MSR focus\"}");

        assertThat(reply).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"text": "Here's a 45-minute plan with an MSR focus.",
                 "proposals": [{"kind": "ADD_PLAN", "tunes": null, "plan": {"planId": null, "before": null,
                   "plan": {"name": "MSR focus", "blocks": [{"kind": "TIMED", "label": "Warm-up", "minutes": 5},
                     {"kind": "TYPE", "type": "MARCH_3_4", "size": 3}, {"kind": "FORMAT", "format": "msr", "count": 3}]}}}]}
                """);
        // get_settings answered as the piper; the bad plan went back as the Plans screen's own error.
        JsonNode settings = ObjectMappers.jsonMapper().valueToTree(SENT.get(1)._body()).get("messages");
        assertThat(settings.get(settings.size() - 1).get("content").get(0).get("content").asText()).contains("\"usualMinutes\":30");
        JsonNode bad = ObjectMappers.jsonMapper().valueToTree(SENT.get(2)._body()).get("messages");
        JsonNode badResult = bad.get(bad.size() - 1).get("content").get(0);
        assertThat(badResult.get("is_error").asBoolean()).isTrue();
        assertThat(badResult.get("content").asText()).isEqualTo("No format with id polka");
        assertThat(plans()).containsExactly("Plan A 1");

        String id = id(reply);
        assertThat(post("/assistant/proposals/" + id + "/apply", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Saved MSR focus.");
        assertThat(plans()).containsExactly("Plan A 1", "MSR focus 2");
        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Took MSR focus back out.");
        assertThat(plans()).containsExactly("Plan A 1");
    }

    @Test
    void aChangeToAPlanKeepsItAsItWasSoUndoPutsItBack() throws Exception {
        var added = post("/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}");
        long plan = Long.parseLong(added.getResponse().getHeader("Location").replaceAll(".*/", ""));
        SCRIPT.add(call("toolu_1", "propose_plan_change", """
                {"planId": %d, "name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "msr", "count": 2},
                 {"kind": "TYPE", "type": "PIOBAIREACHD", "count": 1}]}""".formatted(plan)));
        SCRIPT.add(words("I've added a piobaireachd and a second MSR."));

        String id = id(post("/assistant/messages", "{\"history\": [], \"message\": \"Add a piobaireachd to Plan A\"}"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plan_block", Integer.class)).isEqualTo(1);

        assertThat(post("/assistant/proposals/" + id + "/apply", "{}")).bodyJson().extractingPath("$.text")
                .isEqualTo("Changed Plan A.");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plan_block", Integer.class)).isEqualTo(2);
        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).bodyJson().extractingPath("$.text")
                .isEqualTo("Put Plan A back as it was.");
        assertThat(jdbc.queryForList("SELECT kind || ' ' || count FROM plan_block", String.class)).containsExactly("FORMAT 1");
    }

    @Test
    void undoingANewPlanArchivedSinceSaysSoAndLeavesIt() throws Exception {
        SCRIPT.add(call("toolu_1", "propose_plan", "{\"name\": \"Plan B\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        SCRIPT.add(words("Here it is."));
        String id = id(post("/assistant/messages", "{\"history\": [], \"message\": \"A plan\"}"));
        post("/assistant/proposals/" + id + "/apply", "{}");
        long plan = jdbc.queryForObject("SELECT id FROM session_plan", Long.class);
        mvc.post().uri("/archive/plans/" + plan).exchange();

        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatus(HttpStatus.OK).bodyJson()
                .extractingPath("$.text").isEqualTo("That plan has been archived since, so there's nothing to take back.");
        assertThat(jdbc.queryForObject("SELECT archived FROM session_plan WHERE id = ?", Boolean.class, plan)).isTrue();
    }

    @Test
    void undoLeavesAPlanThePiperHasChangedSince() throws Exception {
        var added = post("/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}");
        long plan = Long.parseLong(added.getResponse().getHeader("Location").replaceAll(".*/", ""));
        SCRIPT.add(call("toolu_1", "propose_plan_change", """
                {"planId": %d, "name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "msr", "count": 2}]}""".formatted(plan)));
        SCRIPT.add(words("Two MSRs now."));
        String id = id(post("/assistant/messages", "{\"history\": [], \"message\": \"Two MSRs in Plan A\"}"));
        post("/assistant/proposals/" + id + "/apply", "{}");
        // Since then the piper has renamed it on the Plans screen.
        mvc.put().uri("/session-plans/" + plan).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Plan A, longer\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\", \"count\": 2}]}")
                .exchange();

        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("You've changed Plan A, longer since, so I've left it as it is.");
        assertThat(plans()).containsExactly("Plan A, longer 1");
        assertThat(jdbc.queryForList("SELECT kind || ' ' || count FROM plan_block", String.class)).containsExactly("FORMAT 2");
    }

    @Test
    void aPlanChangedWhileTheProposalWaitedIsLeftAsThePiperMadeIt() throws Exception {
        var added = post("/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}");
        long plan = Long.parseLong(added.getResponse().getHeader("Location").replaceAll(".*/", ""));
        SCRIPT.add(call("toolu_1", "propose_plan_change", """
                {"planId": %d, "name": "Plan A", "blocks": [{"kind": "TYPE", "type": "PIOBAIREACHD", "count": 1}]}"""
                .formatted(plan)));
        SCRIPT.add(words("A piobaireachd instead."));
        String id = id(post("/assistant/messages", "{\"history\": [], \"message\": \"A piobaireachd in Plan A\"}"));
        // While the proposal waits, the piper makes it two MSRs on the Plans screen; then says yes.
        mvc.put().uri("/session-plans/" + plan).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\", \"count\": 2}]}")
                .exchange();
        // The yes is refused: the plan changed since (builder note 50), so the piper's edit stands.
        assertThat(post("/assistant/proposals/" + id + "/apply", "{}")).hasStatus(HttpStatus.CONFLICT).bodyJson()
                .extractingPath("$.detail").isEqualTo(Versions.CHANGED);
        assertThat(jdbc.queryForList("SELECT kind || ' ' || count FROM plan_block", String.class)).containsExactly("FORMAT 2");
        assertThat(jdbc.queryForObject("SELECT applied_at IS NULL FROM assistant_proposal", Boolean.class)).isTrue();
    }

    @Test
    void undoThatCannotPutAPlanBackBecauseItsSetHasGoneSaysSoAndChangesNothing() throws Exception {
        long tune = Long.parseLong(post("/tunes", "{\"name\": \"Reel A\", \"type\": \"REEL\"}").getResponse()
                .getHeader("Location").replaceAll(".*/", ""));
        long set = Long.parseLong(post("/fixed-sets", "{\"name\": \"Made-up Set\", \"tuneIds\": [" + tune + "]}")
                .getResponse().getHeader("Location").replaceAll(".*/", ""));
        var added = post("/session-plans", """
                {"name": "Plan A", "blocks": [{"kind": "FIXED_SET", "fixedSetId": %d}]}""".formatted(set));
        long plan = Long.parseLong(added.getResponse().getHeader("Location").replaceAll(".*/", ""));
        SCRIPT.add(call("toolu_1", "propose_plan_change", """
                {"planId": %d, "name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "msr"}]}""".formatted(plan)));
        SCRIPT.add(words("An MSR instead of the set."));
        String id = id(post("/assistant/messages", "{\"history\": [], \"message\": \"An MSR instead\"}"));
        post("/assistant/proposals/" + id + "/apply", "{}");
        // The set is in no plan now, so the piper can archive it.
        assertThat(mvc.post().uri("/archive/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("I can't put Plan A back as it was: a set or format it used has been archived since. "
                        + "It's left as it is.");
        assertThat(jdbc.queryForList("SELECT kind || ' ' || count FROM plan_block", String.class)).containsExactly("FORMAT 1");
        // Done with: a second undo has nothing to do.
        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void theAssistantIsToldThePlansLengthAsTheCardWorksItOutAndAResizedPlanReplacesTheFirst() throws Exception {
        // Builder note 41's own: five strathspeys and five reels came to "About 11:35 with rests" on
        // the card (two items, one 2-minute rest between them), while the model said 28 minutes.
        SCRIPT.add(call("toolu_1", "propose_plan", """
                {"name": "Test two", "blocks": [{"kind": "TYPE", "type": "STRATHSPEY", "size": 5},
                 {"kind": "TYPE", "type": "REEL", "size": 5}]}"""));
        SCRIPT.add(call("toolu_2", "propose_plan", """
                {"name": "Test two", "blocks": [{"kind": "TYPE", "type": "STRATHSPEY", "size": 10},
                 {"kind": "TYPE", "type": "REEL", "size": 10}]}"""));
        SCRIPT.add(words("Here it is."));
        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"A 30 minute plan\"}");

        JsonNode first = ObjectMappers.jsonMapper().valueToTree(SENT.get(1)._body()).get("messages");
        String note = first.get(first.size() - 1).get("content").get(0).get("content").asText();
        assertThat(note).contains("about 11:35 with rests").contains("a block of several tunes of one type is one item");
        JsonNode second = ObjectMappers.jsonMapper().valueToTree(SENT.get(2)._body()).get("messages");
        assertThat(second.get(second.size() - 1).get("content").get(0).get("content").asText())
                .contains("about 21:10 with rests").contains("as this one replaced the last");
        // Only the resized plan is shown.
        assertThat(reply).hasStatusOk().bodyJson().extractingPath("$.proposals.length()").isEqualTo(1);
        assertThat(reply).bodyJson().extractingPath("$.proposals[0].plan.plan.blocks[0].size").isEqualTo(10);
    }

    /** A message's words, whether sent as a string or as one text block. */
    private static String said(JsonNode message) {
        JsonNode content = message.get("content");
        return content.isTextual() ? content.asText() : content.get(0).get("text").asText();
    }

    /** The history the stand-in was sent with its first request of the last message. */
    private static JsonNode history() {
        return ObjectMappers.jsonMapper().valueToTree(SENT.getLast()._body()).get("messages");
    }

    @Test
    void laterMessagesTellTheAssistantWhatItProposedAndWhatThePiperDidWithIt() throws Exception {
        // Builder note 41: with words only, the model thought it had never sent its proposals.
        SCRIPT.add(call("toolu_1", "propose_plan", "{\"name\": \"Test two\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        SCRIPT.add(words("Here is Test two."));
        String plan = id(post("/assistant/messages", "{\"history\": [], \"message\": \"A plan\"}"));
        SCRIPT.add(call("toolu_2", "propose_plan", "{\"name\": \"Test three\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        SCRIPT.add(words("Here is Test three."));
        String other = id(post("/assistant/messages", "{\"history\": [], \"message\": \"Another\"}"));
        post("/assistant/proposals/" + plan + "/apply", "{}");

        SCRIPT.add(words("Noted."));
        post("/assistant/messages", """
                {"history": [{"role": "user", "text": "A plan"},
                             {"role": "assistant", "text": "Here is Test two.", "proposals": [{"id": "%s", "declined": false}]},
                             {"role": "user", "text": "Another"},
                             {"role": "assistant", "text": "Here is Test three.", "proposals": [{"id": "%s", "declined": true}]}],
                 "message": "Thanks"}""".formatted(plan, other));
        JsonNode sent = history();
        assertThat(said(sent.get(1))).isEqualTo(
                "Here is Test two.\n\n[Birl: you proposed a new plan, Test two; the piper confirmed it.]");
        assertThat(said(sent.get(3))).isEqualTo(
                "Here is Test three.\n\n[Birl: you proposed a new plan, Test three; the piper said no to it.]");

        // Undone, or not answered yet; and an id that isn't theirs (or isn't there) adds nothing.
        post("/assistant/proposals/" + plan + "/undo", "{}");
        SCRIPT.add(words("Noted."));
        post("/assistant/messages", """
                {"history": [{"role": "user", "text": "A plan"},
                             {"role": "assistant", "text": "Here is Test two.", "proposals": [{"id": "%s", "declined": false},
                               {"id": "00000000-0000-0000-0000-000000000000", "declined": false}]},
                             {"role": "user", "text": "Another"},
                             {"role": "assistant", "text": "Here is Test three.", "proposals": [{"id": "%s", "declined": false}]}],
                 "message": "Thanks"}""".formatted(plan, other));
        sent = history();
        assertThat(said(sent.get(1))).endsWith(
                "[Birl: you proposed a new plan, Test two; the piper confirmed it, then undid it.]");
        assertThat(said(sent.get(3))).endsWith(
                "[Birl: you proposed a new plan, Test three; the piper hasn't answered it yet; its card is still there.]");
    }
}

