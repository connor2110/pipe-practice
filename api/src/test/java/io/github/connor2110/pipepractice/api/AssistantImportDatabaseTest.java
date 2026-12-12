package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
import io.github.connor2110.pipepractice.api.assistant.Proposals;
import io.github.connor2110.pipepractice.api.assistant.TuneImport;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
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
 * Importing a tune list through the assistant (DESIGN.md, "Import preview"), with Claude stood in
 * for: the list goes to Claude, Birl places each name itself, nothing is saved until the piper
 * says yes, and Undo takes it back. All names and data are made up.
 */
@DatabaseTest
class AssistantImportDatabaseTest {

    /** What the stand-in was sent. */
    static final List<MessageCreateParams> SENT = new ArrayList<>();

    /**
     * Reads the list as a model would: a catalogue name in other casing (typed wrongly), one the list
     * gives a type for, one with no type anywhere, one the piper has already, and a repeat.
     */
    static final String PROPOSED = """
            [{"type": "tool_use", "id": "toolu_1", "name": "propose_tunes", "input": {"tunes": [
              {"name": "the made-up farewell", "type": "JIG_6_8", "typeFromList": false},
              {"name": "Made-up Hornpipe", "type": "HORNPIPE", "typeFromList": true},
              {"name": "Made-up Mystery", "type": "UNKNOWN", "typeFromList": false},
              {"name": "Reel A", "type": "REEL", "typeFromList": true},
              {"name": "Made-up Hornpipe", "type": "HORNPIPE", "typeFromList": true}]}}]""";

    @TestConfiguration
    static class StandIn {
        // Its own name, and first choice, so a real key set on the machine running the tests
        // doesn't bring Claude itself in alongside it.
        @Bean
        @Primary
        AssistantModel standInClaude() {
            return params -> {
                SENT.add(params);
                boolean first = SENT.size() == 1;
                String content = first ? PROPOSED : "[{\"type\": \"text\", \"text\": \"I found 4 tunes. One needs a type.\"}]";
                try {
                    return ObjectMappers.jsonMapper().readValue("""
                            {"id": "msg_made_up", "type": "message", "role": "assistant", "model": "claude-sonnet-5-5",
                             "content": %s, "stop_reason": "%s", "stop_sequence": null,
                             "usage": {"input_tokens": 500, "output_tokens": 80}}
                            """.formatted(content, first ? "tool_use" : "end_turn"), Message.class);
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

    @Autowired
    private Proposals proposals;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
        SENT.clear();
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('The Made-up Farewell', 'MARCH_2_4')");
        post("/tunes", "{\"name\": \"Reel A\", \"type\": \"REEL\"}");
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private static String file(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    private int tunes() {
        return jdbc.queryForObject("SELECT count(*) FROM tune", Integer.class);
    }

    @Test
    void aListBecomesAProposalPlacedByBirlAndNothingIsAddedUntilThePiperSaysYes() throws Exception {
        var reply = post("/assistant/messages", """
                {"history": [], "message": "Add these tunes", "file": {"name": "tunes.txt", "data": "%s"}}
                """.formatted(file("Hornpipes\nMade-up Hornpipe\nthe made-up farewell\nMade-up Mystery\nReel A")));

        // The list went to Claude as a document, with the message.
        JsonNode sent = ObjectMappers.jsonMapper().valueToTree(SENT.get(0)._body()).get("messages").get(0).get("content");
        assertThat(sent.get(0).get("type").asText()).isEqualTo("document");
        assertThat(sent.get(0).get("source").get("data").asText()).contains("Made-up Mystery");
        assertThat(sent.get(1).get("text").asText()).isEqualTo("Add these tunes");

        // Birl placed each: the catalogue's spelling and type over the model's; the list's type where
        // the catalogue has nothing; no type for the piper to choose; Reel A they have; no repeat.
        assertThat(reply).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"text": "I found 4 tunes. One needs a type.",
                 "proposals": [{"kind": "ADD_TUNES", "tunes": {
                   "tunes": [{"name": "The Made-up Farewell", "type": "MARCH_2_4", "source": "CATALOGUE"},
                             {"name": "Made-up Hornpipe", "type": "HORNPIPE", "source": "LIST"},
                             {"name": "Made-up Mystery", "type": null, "source": "UNKNOWN"}],
                   "alreadyHave": ["Reel A"]}}]}
                """);
        assertThat(tunes()).isEqualTo(1);

        String id = reply.getResponse().getContentAsString().replaceAll("(?s).*\"id\":\"([0-9a-f-]{36})\".*", "$1");
        var done = post("/assistant/proposals/" + id + "/apply", "{\"chosen\": {\"Made-up Mystery\": \"JIG_6_8\"}}");
        assertThat(done).hasStatusOk().bodyJson().isLenientlyEqualTo("{\"text\": \"Added 3 tunes.\", \"added\": 3, \"left\": []}");
        assertThat(jdbc.queryForList("SELECT name || ' ' || type FROM tune ORDER BY id", String.class)).containsExactly(
                "Reel A REEL", "The Made-up Farewell MARCH_2_4", "Made-up Hornpipe HORNPIPE", "Made-up Mystery JIG_6_8");
        // Once only.
        assertThat(post("/assistant/proposals/" + id + "/apply", "{}")).hasStatus(HttpStatus.CONFLICT);

        // Undo takes back what it added, and only that.
        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Took 3 tunes back out.");
        assertThat(tunes()).isEqualTo(1);
        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void undoLeavesATuneNowInASetAndOneArchivedSinceAndStillTakesTheRestBack() throws Exception {
        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"Add these\"}");
        String id = reply.getResponse().getContentAsString().replaceAll("(?s).*\"id\":\"([0-9a-f-]{36})\".*", "$1");
        post("/assistant/proposals/" + id + "/apply", "{\"chosen\": {\"Made-up Mystery\": \"JIG_6_8\"}}");
        long farewell = jdbc.queryForObject("SELECT id FROM tune WHERE name = 'The Made-up Farewell'", Long.class);
        long hornpipe = jdbc.queryForObject("SELECT id FROM tune WHERE name = 'Made-up Hornpipe'", Long.class);
        // Since then the piper has put the farewell in a set, and archived the hornpipe themselves.
        post("/fixed-sets", "{\"name\": \"Made-up Set\", \"tuneIds\": [" + farewell + "], \"inRotation\": true}");
        mvc.post().uri("/archive/tunes/" + hornpipe).exchange();

        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("Took 1 tune back out. 2 stay, as you've used or changed them since.");
        // The archived hornpipe is kept, to restore.
        assertThat(jdbc.queryForList("SELECT name || ' ' || archived FROM tune ORDER BY id", String.class))
                .containsExactly("Reel A false", "The Made-up Farewell false", "Made-up Hornpipe true");
    }

    @Test
    void undoLeavesATunePlayedSinceOrRenamedOrRetypedOrMadeAFocus() throws Exception {
        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"Add these\"}");
        String id = reply.getResponse().getContentAsString().replaceAll("(?s).*\"id\":\"([0-9a-f-]{36})\".*", "$1");
        post("/assistant/proposals/" + id + "/apply", "{\"chosen\": {\"Made-up Mystery\": \"JIG_6_8\"}}");
        long farewell = jdbc.queryForObject("SELECT id FROM tune WHERE name = 'The Made-up Farewell'", Long.class);
        long hornpipe = jdbc.queryForObject("SELECT id FROM tune WHERE name = 'Made-up Hornpipe'", Long.class);
        // Since then the piper has played the farewell, and renamed the hornpipe.
        post("/sessions", """
                {"date": "2026-12-05", "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}
                """.formatted(farewell));
        mvc.put().uri("/tunes/" + hornpipe).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Made-up Hornpipe No. 2\", \"type\": \"HORNPIPE\"}").exchange();

        assertThat(post("/assistant/proposals/" + id + "/undo", "{}")).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("Took 1 tune back out. 2 stay, as you've used or changed them since.");
        assertThat(jdbc.queryForList("SELECT name FROM tune ORDER BY id", String.class))
                .containsExactly("Reel A", "The Made-up Farewell", "Made-up Hornpipe No. 2");
    }

    @Test
    void twoYesesAtOnceAddTheTunesOnce() throws Exception {
        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"Add these\"}");
        String id = reply.getResponse().getContentAsString().replaceAll("(?s).*\"id\":\"([0-9a-f-]{36})\".*", "$1");

        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> { start.await(); return post("/assistant/proposals/" + id + "/apply", "{}"); });
            var second = pool.submit(() -> { start.await(); return post("/assistant/proposals/" + id + "/apply", "{}"); });
            start.countDown();
            assertThat(List.of(first.get().getResponse().getStatus(), second.get().getResponse().getStatus()))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(jdbc.queryForList("SELECT name FROM tune ORDER BY id", String.class))
                .containsExactly("Reel A", "The Made-up Farewell", "Made-up Hornpipe");
    }

    @Test
    void aTuneLeftWithoutATypeIsNotAddedAndIsNamed() throws Exception {
        var reply = post("/assistant/messages", "{\"history\": [], \"message\": \"Add these\"}");
        String id = reply.getResponse().getContentAsString().replaceAll("(?s).*\"id\":\"([0-9a-f-]{36})\".*", "$1");

        assertThat(post("/assistant/proposals/" + id + "/apply", "{}")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"text": "Added 2 tunes. 1 still needs a type.", "added": 2, "left": ["Made-up Mystery"]}
                """);
    }

    @Test
    void aFileItCannotReadIsAPlainSentenceAndNeverReachesClaude() {
        assertThat(post("/assistant/messages", """
                {"history": [], "message": "Add these", "file": {"name": "tunes.pages", "data": "%s"}}
                """.formatted(file("made up")))).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail")
                .isEqualTo("I can't read that kind of file. I can read Word (.docx), PDF, Excel (.xlsx), CSV, plain text "
                        + "or calendar (.ics) files, up to 5 MB.");
        assertThat(SENT).isEmpty();
    }

    @Test
    void aPipersOwnTheStandsWithTheCataloguesTypeAndIsNeverAddedTwice() {
        // Builder note 44 (Connor, 10 Dec 2026): when only a leading "The" differs, the piper's
        // spelling stands; with or without it, it's the same tune (PLAN.md section 9).
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Made-up Sheepwife', 'REEL'), ('Made-up Curlew', 'SLOW_AIR')");
        post("/tunes", "{\"name\": \"Made-up Curlew\", \"type\": \"SLOW_AIR\"}");

        var proposal = proposals.proposeTunes(List.of(
                new Proposals.Read("The Made-up Sheepwife", "UNKNOWN", false),
                new Proposals.Read("Made-up Sheepwife", "UNKNOWN", false),
                new Proposals.Read("The Made-up Curlew", "UNKNOWN", false)));

        assertThat(proposal.tunes().tunes()).containsExactly(
                new TuneImport.Tune("The Made-up Sheepwife", TuneType.REEL, TuneImport.Source.CATALOGUE));
        assertThat(proposal.tunes().alreadyHave()).containsExactly("The Made-up Curlew");
    }

    @Test
    void aNameTheCatalogueHasUnderTwoTypesTakesTheListsTypeOrIsLeftToThePiper() {
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Made-up Twice', 'REEL'), ('Made-up Twice', 'JIG_6_8')");

        // The model's own type is no help: only the list's choosing between the two.
        assertThat(proposals.proposeTunes(List.of(new Proposals.Read("made-up twice", "REEL", false))).tunes().tunes())
                .containsExactly(new TuneImport.Tune("Made-up Twice", null, TuneImport.Source.UNKNOWN, List.of(
                        new TuneImport.Choice(TuneType.REEL, "CATALOGUE"), new TuneImport.Choice(TuneType.JIG_6_8, "CATALOGUE"))));
        assertThat(proposals.proposeTunes(List.of(new Proposals.Read("made-up twice", "JIG_6_8", true))).tunes().tunes())
                .containsExactly(new TuneImport.Tune("Made-up Twice", TuneType.JIG_6_8, TuneImport.Source.CATALOGUE));
        assertThat(tunes()).isEqualTo(1);
    }

    @Test
    void whenTheListAndTheCatalogueDisagreeThePiperPicksAndTheirWordInTheChatIsFinal() throws Exception {
        // Builder note 32: a list's "12/8 Jigs" heading against a catalogue that has the tune as a 2/4.
        var listSays = proposals.proposeTunes(List.of(new Proposals.Read("the made-up farewell", "JIG_6_8", true)));
        assertThat(listSays.tunes().tunes()).containsExactly(new TuneImport.Tune("The Made-up Farewell", null,
                TuneImport.Source.CHOOSE, List.of(new TuneImport.Choice(TuneType.JIG_6_8, "LIST"),
                        new TuneImport.Choice(TuneType.MARCH_2_4, "CATALOGUE"))));
        // The list agreeing with the catalogue is no choice at all.
        assertThat(proposals.proposeTunes(List.of(new Proposals.Read("the made-up farewell", "MARCH_2_4", true)))
                .tunes().tunes()).containsExactly(new TuneImport.Tune("The Made-up Farewell", TuneType.MARCH_2_4,
                        TuneImport.Source.CATALOGUE));
        // The piper said "it's a jig" in the chat: final, over the catalogue, spelt as the catalogue has it.
        assertThat(proposals.proposeTunes(List.of(new Proposals.Read("the made-up farewell", "JIG_6_8", false, true)))
                .tunes().tunes()).containsExactly(new TuneImport.Tune("The Made-up Farewell", TuneType.JIG_6_8,
                        TuneImport.Source.PIPER));

        // Picked with a button, it's added as the piper picked, and the pair is noted for the catalogue.
        var done = post("/assistant/proposals/" + listSays.id() + "/apply", "{\"chosen\": {\"The Made-up Farewell\": \"JIG_6_8\"}}");
        assertThat(done).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Added 1 tune.");
        assertThat(jdbc.queryForObject("SELECT type FROM tune WHERE name = 'The Made-up Farewell'", String.class)).isEqualTo("JIG_6_8");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM unlisted_tune_name WHERE name = 'The Made-up Farewell' AND type = 'JIG_6_8'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void tunesThePiperHasCanBeRenamedOrRetypedOnAYesAndUndoPutsThemBack() throws Exception {
        long reel = jdbc.queryForObject("SELECT id FROM tune WHERE name = 'Reel A'", Long.class);
        post("/tunes", "{\"name\": \"Made-up Skye\", \"type\": \"REEL\"}");
        long skye = jdbc.queryForObject("SELECT id FROM tune WHERE name = 'Made-up Skye'", Long.class);

        var proposal = proposals.proposeTuneChanges(List.of(
                new Proposals.TuneChange(skye, null, null, "", TuneType.JIG_6_8, null),
                new Proposals.TuneChange(reel, null, null, "Reel B", TuneType.REEL, null)));
        assertThat(proposal.kind()).isEqualTo("CHANGE_TUNES");
        assertThat(proposal.changes().tunes()).containsExactly(
                new Proposals.TuneChange(skye, "Made-up Skye", TuneType.REEL, "Made-up Skye", TuneType.JIG_6_8, 0L),
                new Proposals.TuneChange(reel, "Reel A", TuneType.REEL, "Reel B", TuneType.REEL, 0L));
        // Nothing changes until the yes.
        assertThat(jdbc.queryForList("SELECT name || ' ' || type FROM tune ORDER BY id", String.class))
                .containsExactly("Reel A REEL", "Made-up Skye REEL");

        assertThat(post("/assistant/proposals/" + proposal.id() + "/apply", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Changed 2 tunes.");
        assertThat(jdbc.queryForList("SELECT name || ' ' || type || ' ' || length_seconds FROM tune ORDER BY id", String.class))
                .containsExactly("Reel B REEL 50", "Made-up Skye JIG_6_8 65");

        // The piper renames Reel B again themselves: Undo leaves it, and puts the jig back as a reel.
        mvc.put().uri("/tunes/" + reel).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel C\", \"type\": \"REEL\"}").exchange();
        assertThat(post("/assistant/proposals/" + proposal.id() + "/undo", "{}")).hasStatusOk().bodyJson()
                .extractingPath("$.text").isEqualTo("Put 1 tune back as it was. 1 left as it is, as you've changed it since.");
        assertThat(jdbc.queryForList("SELECT name || ' ' || type || ' ' || length_seconds FROM tune ORDER BY id", String.class))
                .containsExactly("Reel C REEL 50", "Made-up Skye REEL 50");
    }

    @Test
    void aChangeToATuneThatIsNotThereOrThatChangesNothingIsRefused() {
        long reel = jdbc.queryForObject("SELECT id FROM tune WHERE name = 'Reel A'", Long.class);
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException().isThrownBy(() -> proposals.proposeTuneChanges(
                List.of(new Proposals.TuneChange(reel + 99, null, null, "", TuneType.JIG_6_8, null)))).withMessageContaining("list_tunes");
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException().isThrownBy(() -> proposals.proposeTuneChanges(
                List.of(new Proposals.TuneChange(reel, null, null, "Reel A", TuneType.REEL, null)))).withMessageContaining("nothing to change");
    }

    @Test
    void aProposalThatIsNotThereIsNotFound() {
        assertThat(post("/assistant/proposals/00000000-0000-0000-0000-000000000000/apply", "{}"))
                .hasStatus(HttpStatus.NOT_FOUND);
    }
}
