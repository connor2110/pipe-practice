package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Names pipers add that the catalogue doesn't have, counted to check and add later (PLAN.md,
 * "Learn from the names pipers type"). All the names are made up.
 */
@DatabaseTest
class UnlistedTuneNamesDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void aCatalogueWithOneName() {
        Tables.empty(jdbc);
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Catalogued Made-up’s Reel', 'REEL')");
    }

    private MvcTestResult add(String name, String type) {
        return mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"" + name + "\", \"type\": \"" + type + "\"}").exchange();
    }

    private static long id(MvcTestResult created) {
        String location = created.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void namesNotInTheCatalogueAreCountedHoweverTheyAreTyped() {
        add("Unlisted Made-up March", "MARCH_2_4");
        add("unlisted  made-up march", "MARCH_2_4");
        add("Unlisted Made-up March", "MARCH_6_8");
        add("Other Made-up Jig", "JIG_6_8");
        // In the catalogue already, with a plain apostrophe and other case: not counted.
        add("catalogued made-up's reel", "REEL");

        String today = LocalDate.now().toString();
        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson().isStrictlyEqualTo("""
                [{"name": "Unlisted Made-up March", "type": "MARCH_2_4", "times": 2, "lastAdded": "%1$s", "alsoTyped": [], "catalogueTypes": []},
                 {"name": "Other Made-up Jig", "type": "JIG_6_8", "times": 1, "lastAdded": "%1$s", "alsoTyped": [], "catalogueTypes": []},
                 {"name": "Unlisted Made-up March", "type": "MARCH_6_8", "times": 1, "lastAdded": "%1$s", "alsoTyped": [], "catalogueTypes": []}]
                """.formatted(today));
    }

    @Test
    void aNewNameOrTypeCountsButOtherChangesDont() {
        long tune = id(add("First Made-up Name", "REEL"));
        String renamed = "{\"name\": \"Second Made-up Name\", \"type\": \"REEL\", \"inRotation\": false}";
        mvc.put().uri("/tunes/" + tune).contentType(MediaType.APPLICATION_JSON).content(renamed).exchange();
        // Only paused: the same name and type again.
        mvc.put().uri("/tunes/" + tune).contentType(MediaType.APPLICATION_JSON).content(renamed).exchange();

        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson()
                .extractingPath("$[*].name").asArray().containsExactlyInAnyOrder("First Made-up Name", "Second Made-up Name");
        assertThat(jdbc.queryForObject("SELECT SUM(times) FROM unlisted_tune_name", Integer.class)).isEqualTo(2);
    }

    @Test
    void aNameTheCatalogueGainsLaterIsNoLongerListed() {
        add("Soon Catalogued Made-up Air", "SLOW_AIR");
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Soon Catalogued Made-up Air', 'SLOW_AIR')");

        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson().isStrictlyEqualTo("[]");
    }

    private MvcTestResult send(String method, String uri, String name, String type) {
        var request = "POST".equals(method) ? mvc.post() : mvc.delete();
        return request.uri(uri).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"" + name + "\", \"type\": \"" + type + "\"}").exchange();
    }

    @Test
    void anAdminAddsANameUnderABetterSpellingOrDismissesOne() {
        add("Made-up Tune, Spelt Badly", "REEL");
        add("Not Really A Tune", "JIG_6_8");

        // Added to the catalogue as it should be spelt, and the review's spelling taken off.
        assertThat(send("POST", "/tune-names", "Made-up Tune, Spelt Well", "REEL")).hasStatus(HttpStatus.CREATED);
        assertThat(send("POST", "/tune-names", "Made-up Tune, Spelt Well", "REEL")).hasStatusOk();
        assertThat(send("DELETE", "/tune-names/unlisted", "made-up tune, spelt badly", "REEL"))
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(send("DELETE", "/tune-names/unlisted", "Not Really A Tune", "JIG_6_8")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson().isStrictlyEqualTo("[]");
        assertThat(mvc.get().uri("/tune-names").param("search", "spelt").exchange()).bodyJson()
                .isStrictlyEqualTo("[{\"name\": \"Made-up Tune, Spelt Well\", \"type\": \"REEL\"}]");
        // Only names added from the review are in the download, ready for the private file.
        var download = mvc.get().uri("/tune-names/reviewed.csv").exchange();
        assertThat(download).hasStatusOk().hasContentTypeCompatibleWith("text/csv");
        assertThat(download).bodyText().isEqualTo("name,type\r\n\"Made-up Tune, Spelt Well\",REEL\r\n");
        assertThat(send("POST", "/tune-names", " ", "REEL")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void spellingsOfOneTuneAreOneRowAndGoTogether() {
        add("The Made-up 79th's Farewell", "MARCH_2_4");
        add("The Made-up 79th's Farewell", "MARCH_2_4");
        add("Made-up 79th Farewell, The", "MARCH_2_4");
        add("Made-up 79th Farewell", "MARCH_6_8");

        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"name": "The Made-up 79th's Farewell", "type": "MARCH_2_4", "times": 3,
                  "alsoTyped": ["Made-up 79th Farewell, The"]},
                 {"name": "Made-up 79th Farewell", "type": "MARCH_6_8", "times": 1, "alsoTyped": []}]
                """);

        send("DELETE", "/tune-names/unlisted", "Made-up 79th Farewell, The", "MARCH_2_4");
        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson()
                .extractingPath("$[*].type").asArray().containsExactly("MARCH_6_8");
    }

    @Test
    void aNameWithOrWithoutALeadingTheIsTheCataloguesTune() {
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Made-up Duchess of Somewhere', 'MARCH_2_4')");
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('The Made-up Gathering', 'REEL')");
        add("The Made-up Duchess of Somewhere", "MARCH_2_4");
        add("Made-up Gathering", "REEL");

        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson().isStrictlyEqualTo("[]");
        // And the search finds it typed with "the".
        assertThat(mvc.get().uri("/tune-names").param("search", "the made-up duchess").exchange()).bodyJson()
                .extractingPath("$[*].name").asArray().containsExactly("Made-up Duchess of Somewhere");
    }

    @Test
    void aNameTheCatalogueHasUnderAnotherTypeSaysWhichSoItsTypeCanWin() {
        // Connor, 11 Dec 2026: the review can set a type instead of the catalogue's.
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Made-up Other Type', 'JIG_6_8')");
        mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"The Made-up Other Type\", \"type\": \"JIG_12_8\"}").exchange();

        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"name": "The Made-up Other Type", "type": "JIG_12_8", "catalogueTypes": ["JIG_6_8"]}]""");
    }
}

