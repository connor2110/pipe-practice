package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Tune keys (Connor, 5 Dec 2026), through the API and PostgreSQL. All names are made up. */
@DatabaseTest
class TuneKeysDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    /** Its delete is what Undo of an assistant import uses: the screens archive. */
    @Autowired
    private io.github.connor2110.pipepractice.api.tune.TuneService tuneService;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
    }

    private MvcTestResult send(String method, String uri, String json) {
        var request = "POST".equals(method) ? mvc.post() : "PUT".equals(method) ? mvc.put() : mvc.get();
        return request.uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private long tune(String name, String type, String key) {
        String location = send("POST", "/tunes", "{\"name\": \"" + name + "\", \"type\": \"" + type + "\""
                + (key == null ? "" : ", \"key\": \"" + key + "\"") + "}").getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void aKeyIsKeptWhenLeftOutAndTakenOffWithNone() {
        long reel = tune("Made-up Reel", "REEL", "D");
        assertThat(mvc.get().uri("/tunes/" + reel).exchange()).bodyJson().extractingPath("$.key").isEqualTo("D");

        assertThat(send("PUT", "/tunes/" + reel, "{\"name\": \"Made-up Reel\", \"type\": \"REEL\", \"notes\": \"x\"}"))
                .bodyJson().extractingPath("$.key").isEqualTo("D");
        assertThat(send("PUT", "/tunes/" + reel, "{\"name\": \"Made-up Reel\", \"type\": \"REEL\", \"key\": \"NONE\"}"))
                .bodyJson().extractingPath("$.key").isNull();
        assertThat(send("PUT", "/tunes/" + reel, "{\"name\": \"Made-up Reel\", \"type\": \"REEL\", \"key\": \"E\"}"))
                .hasStatus(org.springframework.http.HttpStatus.BAD_REQUEST);
    }

    @Test
    void renamingATuneKeptInItsKeyVotesForTheNewName() {
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Made-up Right Name', 'REEL')");
        long reel = tune("Made-up Wrong Name", "REEL", "G");
        send("PUT", "/tunes/" + reel, "{\"name\": \"Made-up Right Name\", \"type\": \"REEL\", \"key\": \"G\"}");

        assertThat(mvc.get().uri("/tune-names").param("search", "right name").exchange()).bodyJson()
                .extractingPath("$[0].key").isEqualTo("G");
    }

    @Test
    void aCatalogueNameIsSuggestedInTheKeyPipersAgreeOn() {
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Made-up Gathering', 'MARCH_2_4')");
        tune("Made-up Gathering", "MARCH_2_4", "A");
        tune("made-up  gathering", "MARCH_2_4", "A");
        tune("Made-up Gathering", "MARCH_2_4", "D");

        // Two in three say A.
        assertThat(mvc.get().uri("/tune-names").param("search", "gathering").exchange()).bodyJson()
                .isStrictlyEqualTo("[{\"name\": \"Made-up Gathering\", \"type\": \"MARCH_2_4\", \"key\": \"A\"}]");

        tune("Made-up Gathering", "MARCH_2_4", "D");
        // Two and two: no agreement, so no key suggested.
        assertThat(mvc.get().uri("/tune-names").param("search", "gathering").exchange()).bodyJson()
                .isStrictlyEqualTo("[{\"name\": \"Made-up Gathering\", \"type\": \"MARCH_2_4\"}]");
    }

    @Test
    void withTuneKeysOnAnItemTakesADifferentKeyAmongTunesEquallyBehind() {
        tune("Made-up March 1", "MARCH_6_8", "A");
        tune("Made-up March 2", "MARCH_6_8", "A");
        tune("Made-up March 3", "MARCH_6_8", "D");
        String plan = send("POST", "/session-plans", """
                {"name": "Two 6/8s", "blocks": [{"kind": "TYPE", "type": "MARCH_6_8", "size": 2}]}
                """).getResponse().getHeader("Location");
        String tonight = "{\"date\": \"2026-12-05\", \"sessionPlanId\": " + plan.substring(plan.lastIndexOf('/') + 1) + "}";

        // Off: the first two, both in A.
        assertThat(send("POST", "/sessions/recommend", tonight)).bodyJson()
                .extractingPath("$.items[0].tunes[*].name").asArray().containsExactly("Made-up March 1", "Made-up March 2");
        // Advanced alone isn't enough: Tune keys has to be on as well.
        send("PUT", "/settings", "{\"usualMinutes\": 30, \"advanced\": true}");
        assertThat(send("POST", "/sessions/recommend", tonight)).bodyJson()
                .extractingPath("$.items[0].tunes[*].name").asArray().containsExactly("Made-up March 1", "Made-up March 2");

        send("PUT", "/settings", "{\"usualMinutes\": 30, \"tuneKeys\": true}");
        assertThat(send("POST", "/sessions/recommend", tonight)).bodyJson()
                .extractingPath("$.items[0].tunes[*].name").asArray().containsExactly("Made-up March 1", "Made-up March 3");
    }

    @Test
    void aCorrectedKeyTakesBackItsOldVoteAndSoDoesDeleting() {
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Made-up Hornpipe', 'HORNPIPE')");
        long hornpipe = tune("Made-up Hornpipe", "HORNPIPE", "D");
        // Corrected to A: one vote, for A, so A is suggested.
        send("PUT", "/tunes/" + hornpipe, "{\"name\": \"Made-up Hornpipe\", \"type\": \"HORNPIPE\", \"key\": \"A\"}");
        assertThat(mvc.get().uri("/tune-names").param("search", "made-up hornpipe").exchange()).bodyJson()
                .extractingPath("$[0].key").isEqualTo("A");
        assertThat(jdbc.queryForObject("SELECT SUM(votes) FROM tune_name_key", Integer.class)).isEqualTo(1);

        // Archived, it keeps its vote; taken back out (Undo), the vote goes with it.
        mvc.post().uri("/archive/tunes/" + hornpipe).exchange();
        assertThat(jdbc.queryForObject("SELECT SUM(votes) FROM tune_name_key", Integer.class)).isEqualTo(1);
        tuneService.delete(hornpipe);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tune_name_key", Integer.class)).isZero();
    }

    @Test
    void renamingWithoutSayingTheKeyMovesItsVoteToTheNewName() {
        long reel = tune("Made-up Foo", "REEL", "D");
        long other = tune("Made-up Bar", "REEL", "D");
        // Renamed with Tune keys off: the app sends no key, and the tune keeps D.
        send("PUT", "/tunes/" + reel, "{\"name\": \"Made-up Bar\", \"type\": \"REEL\"}");

        assertThat(mvc.get().uri("/tunes/" + reel).exchange()).bodyJson().extractingPath("$.key").isEqualTo("D");
        assertThat(jdbc.queryForList("SELECT name_key || '/' || key || '/' || votes FROM tune_name_key", String.class))
                .containsExactly("made-up bar/D/2");

        // Deleting it takes back its own vote, not the other tune's.
        tuneService.delete(reel);
        assertThat(jdbc.queryForList("SELECT name_key || '/' || key || '/' || votes FROM tune_name_key", String.class))
                .containsExactly("made-up bar/D/1");
        assertThat(mvc.get().uri("/tunes/" + other).exchange()).bodyJson().extractingPath("$.key").isEqualTo("D");
    }
}
