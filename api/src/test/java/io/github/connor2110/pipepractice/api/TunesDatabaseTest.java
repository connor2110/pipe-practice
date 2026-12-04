package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Tunes, tune names and settings through the API, stored in PostgreSQL. All data is made up. */
@DatabaseTest
class TunesDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TuneRepository tunes;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void startEmpty() {
        tunes.deleteAll();
        jdbc.update("DELETE FROM tune_name");
        jdbc.update("UPDATE settings SET usual_minutes = 30, target_date = NULL");
    }

    @Test
    void aTuneIsStoredChangedAndDeleted() {
        var added = mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": " Piobaireachd A ", "type": "PIOBAIREACHD", "piobaireachdLength": "MEDIUM"}
                        """)
                .exchange();
        assertThat(added).hasStatus(HttpStatus.CREATED);
        String location = added.getResponse().getHeader("Location");

        assertThat(mvc.get().uri(location).exchange()).bodyJson()
                .isLenientlyEqualTo("""
                        {"name": "Piobaireachd A", "type": "PIOBAIREACHD", "lengthSeconds": 720, "notes": "",
                         "inRotation": true}
                        """);

        assertThat(mvc.put().uri(location).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Piobaireachd A", "type": "PIOBAIREACHD", "lengthSeconds": 900, "inRotation": false}
                        """)
                .exchange()).bodyJson().extractingPath("$.inRotation").isEqualTo(false);
        assertThat(tunes.findAll()).singleElement()
                .satisfies(tune -> assertThat(tune.toEngine().length().toMinutes()).isEqualTo(15));

        assertThat(mvc.delete().uri(location).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri(location).exchange()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void tunesAreListedInTheOrderAdded() {
        for (String name : new String[] {"Reel C", "Reel A", "Reel B"}) {
            mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\": \"" + name + "\", \"type\": \"REEL\"}").exchange();
        }

        assertThat(mvc.get().uri("/tunes").exchange()).bodyJson().extractingPath("$[*].name")
                .asArray().containsExactly("Reel C", "Reel A", "Reel B");
    }

    @Test
    void tuneNamesStartingWithTheTextComeFirstIgnoringCase() {
        jdbc.update("""
                INSERT INTO tune_name (name, type) VALUES
                    ('Example Glen Reel', 'REEL'),
                    ('The Glen Example', 'MARCH_2_4'),
                    ('Glenside Made-up Jig', 'JIG'),
                    ('100% Invented', 'REEL')
                """);

        var result = mvc.get().uri("/tune-names").param("search", "GLEN").exchange();

        assertThat(result).bodyJson().isStrictlyEqualTo("""
                [{"name": "Glenside Made-up Jig", "type": "JIG"},
                 {"name": "Example Glen Reel", "type": "REEL"},
                 {"name": "The Glen Example", "type": "MARCH_2_4"}]
                """);
        assertThat(mvc.get().uri("/tune-names").param("search", "0%").exchange()).bodyJson()
                .extractingPath("$[*].name").asArray().containsExactly("100% Invented");
        assertThat(mvc.get().uri("/tune-names").param("search", "glen").param("limit", "1").exchange()).bodyJson()
                .extractingPath("$.length()").isEqualTo(1);
    }

    @Test
    void settingsAreReadAndReplaced() {
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .isStrictlyEqualTo("""
                        {"usualMinutes": 30, "targetDate": null}
                        """);

        var replaced = mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"usualMinutes": 45, "targetDate": "2027-03-14"}
                        """)
                .exchange();

        assertThat(replaced).hasStatusOk();
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .isStrictlyEqualTo("""
                        {"usualMinutes": 45, "targetDate": "2027-03-14"}
                        """);
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 0}").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theOpenApiDocsDescribeTheEndpoints() {
        assertThat(mvc.get().uri("/v3/api-docs").exchange()).bodyJson()
                .extractingPath("$.paths").asMap().containsKeys("/tunes", "/tunes/{id}", "/tune-names", "/settings");
    }
}
