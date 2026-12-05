package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
        add("Other Made-up Jig", "JIG");
        // In the catalogue already, with a plain apostrophe and other case: not counted.
        add("catalogued made-up's reel", "REEL");

        String today = LocalDate.now().toString();
        assertThat(mvc.get().uri("/tune-names/unlisted").exchange()).bodyJson().isStrictlyEqualTo("""
                [{"name": "Unlisted Made-up March", "type": "MARCH_2_4", "times": 2, "lastAdded": "%1$s"},
                 {"name": "Other Made-up Jig", "type": "JIG", "times": 1, "lastAdded": "%1$s"},
                 {"name": "Unlisted Made-up March", "type": "MARCH_6_8", "times": 1, "lastAdded": "%1$s"}]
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
}
