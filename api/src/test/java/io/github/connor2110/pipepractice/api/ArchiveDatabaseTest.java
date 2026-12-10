package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Archiving (builder note 33): an archived tune, set, format or plan leaves the lists and
 * recommendations, is listed under "Archived", stays in the piper's download, and comes back as it
 * was. All data is made up.
 */
@DatabaseTest
class ArchiveDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
    }

    private MvcTestResult send(String method, String uri, String json) {
        var request = method.equals("PUT") ? mvc.put().uri(uri) : mvc.post().uri(uri);
        return request.contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private long id(MvcTestResult created) {
        return Long.parseLong(created.getResponse().getHeader("Location").replaceAll(".*/", ""));
    }

    private MvcTestResult archive(String kind, long id) {
        return mvc.post().uri("/archive/" + kind + "/" + id).exchange();
    }

    private MvcTestResult restore(String kind, long id) {
        return mvc.post().uri("/archive/" + kind + "/" + id + "/restore").exchange();
    }

    @Test
    void archivedItemsLeaveTheListsAreListedAsArchivedAndComeBackAsTheyWere() {
        long jig = id(send("POST", "/tunes", "{\"name\": \"Made-up Jig\", \"type\": \"JIG_6_8\", \"notes\": \"Watch the birls\"}"));
        long reel = id(send("POST", "/tunes", "{\"name\": \"Made-up Reel\", \"type\": \"REEL\"}"));
        long set = id(send("POST", "/fixed-sets", "{\"name\": \"Made-up Medley\", \"tuneIds\": [" + reel + "]}"));
        long format = id(send("POST", "/formats", "{\"name\": \"Air and jig\", \"slots\": [\"SLOW_AIR\", \"JIG_6_8\"]}"));
        long plan = id(send("POST", "/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));

        assertThat(archive("tunes", jig)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(archive("fixed-sets", set)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(archive("formats", format)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(archive("plans", plan)).hasStatus(HttpStatus.NO_CONTENT);
        // Twice changes nothing.
        assertThat(archive("tunes", jig)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri("/tunes").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .containsExactly("Made-up Reel");
        assertThat(mvc.get().uri("/progress").param("date", "2026-12-08").exchange()).bodyJson()
                .extractingPath("$.tunes[*].name").asArray().containsExactly("Made-up Reel");
        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(0);
        assertThat(mvc.get().uri("/formats").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .doesNotContain("Air and jig");
        assertThat(mvc.get().uri("/session-plans").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(0);
        assertThat(mvc.get().uri("/archive").exchange()).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"tunes": [{"kind": "TUNE", "id": %d, "name": "Made-up Jig", "type": "JIG_6_8"}],
                 "fixedSets": [{"kind": "FIXED_SET", "id": %d, "name": "Made-up Medley"}],
                 "formats": [{"kind": "FORMAT", "id": %d, "name": "Air and jig"}],
                 "plans": [{"kind": "PLAN", "id": %d, "name": "Plan A"}]}
                """.formatted(jig, set, format, plan));
        // The piper's download still has them, marked archived.
        assertThat(mvc.get().uri("/account/data").exchange()).bodyJson()
                .extractingPath("$.tunes[?(@.name == 'Made-up Jig')].archived").asArray().containsExactly(true);

        assertThat(restore("tunes", jig)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(restore("fixed-sets", set)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(restore("formats", format)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(restore("plans", plan)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/tunes/" + jig).exchange()).bodyJson().extractingPath("$.notes").isEqualTo("Watch the birls");
        assertThat(mvc.get().uri("/tunes").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(2);
        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().extractingPath("$[0].tuneIds").isEqualTo(
                java.util.List.of((int) reel));
        assertThat(mvc.get().uri("/archive").exchange()).bodyJson().isLenientlyEqualTo("""
                {"tunes": [], "fixedSets": [], "formats": [], "plans": []}""");
    }

    @Test
    void anArchivedPlanLeavesTheRotationAndARestoredOneGoesAtTheEnd() {
        long a = id(send("POST", "/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        long b = id(send("POST", "/session-plans", "{\"name\": \"Plan B\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        long c = id(send("POST", "/session-plans", "{\"name\": \"Plan C\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        archive("plans", a);

        // Reordered without it: only the plans in use are given.
        assertThat(send("PUT", "/session-plans/order", "{\"planIds\": [" + c + ", " + b + "]}")).hasStatusOk()
                .bodyJson().extractingPath("$[*].name").asArray().containsExactly("Plan C", "Plan B");
        assertThat(send("PUT", "/session-plans/order", "{\"planIds\": [" + a + ", " + c + ", " + b + "]}"))
                .hasStatus(HttpStatus.BAD_REQUEST);

        restore("plans", a);
        assertThat(mvc.get().uri("/session-plans").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .containsExactly("Plan C", "Plan B", "Plan A");
    }

    @Test
    void somethingNotThereOrOfNoKnownKindIsNotFound() {
        assertThat(archive("tunes", 999)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(restore("plans", 999)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(archive("accounts", 1)).hasStatus(HttpStatus.NOT_FOUND);
    }
}
