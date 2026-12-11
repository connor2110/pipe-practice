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
        Tables.empty(jdbc);
    }

    @Test
    void aTuneIsStoredChangedAndArchived() {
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
                .satisfies(tune -> assertThat(tune.toEngine(false).length().toMinutes()).isEqualTo(15));

        // The screens archive; nothing but the account is truly deleted (builder note 33).
        assertThat(mvc.delete().uri(location).exchange()).hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(mvc.post().uri("/archive" + location).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/tunes").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(0);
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
                    ('Glenside Made-up Jig', 'JIG_6_8'),
                    ('100% Invented', 'REEL')
                """);

        var result = mvc.get().uri("/tune-names").param("search", "GLEN").exchange();

        assertThat(result).bodyJson().isStrictlyEqualTo("""
                [{"name": "Glenside Made-up Jig", "type": "JIG_6_8"},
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
        // Earlier tests may have saved the settings: each save is a new version (Versions).
        mvc.get().uri("/settings").exchange();
        long version = jdbc.queryForObject("SELECT version FROM settings WHERE account_id = 1", Long.class);
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .isStrictlyEqualTo("""
                        {"usualMinutes": 30, "targetDate": null, "targetName": null,
                         "usualLengths": {"MARCH_2_4": 110, "MARCH_3_4": 70, "MARCH_4_4": 95, "MARCH_6_8": 95,
                                          "MARCH_9_8": 70, "MARCH_12_8": 95,
                                          "STRATHSPEY": 65, "REEL": 50, "HORNPIPE": 95, "JIG_6_8": 65, "JIG_9_8": 65, "JIG_12_8": 65, "SLOW_AIR": 105},
                         "piobaireachdLengths": {"SHORT": 420, "MEDIUM": 720, "LONG": 1200}, "advanced": false, "tuneKeys": false, "restSeconds": 120, "version": %d}
                        """.formatted(version));

        var replaced = mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"usualMinutes": 45, "targetDate": "2027-03-14", "targetName": "Winter competition"}
                        """)
                .exchange();

        assertThat(replaced).hasStatusOk();
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .isStrictlyEqualTo("""
                        {"usualMinutes": 45, "targetDate": "2027-03-14", "targetName": "Winter competition",
                         "usualLengths": {"MARCH_2_4": 110, "MARCH_3_4": 70, "MARCH_4_4": 95, "MARCH_6_8": 95,
                                          "MARCH_9_8": 70, "MARCH_12_8": 95,
                                          "STRATHSPEY": 65, "REEL": 50, "HORNPIPE": 95, "JIG_6_8": 65, "JIG_9_8": 65, "JIG_12_8": 65, "SLOW_AIR": 105},
                         "piobaireachdLengths": {"SHORT": 420, "MEDIUM": 720, "LONG": 1200}, "advanced": false, "tuneKeys": false, "restSeconds": 120, "version": %d}
                        """.formatted(version + 1));
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 0}").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
        // A length over an hour is a typo.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"usualLengths\": {\"REEL\": 3601}}").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
        // A name's length is counted without the spaces round it.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"targetDate\": \"2027-03-14\", \"targetName\": \"  " + "a".repeat(100) + "  \"}")
                .exchange()).hasStatusOk();
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"targetDate\": \"2027-03-14\", \"targetName\": \"" + "a".repeat(101) + "\"}")
                .exchange()).hasStatus(HttpStatus.BAD_REQUEST);
        // A date needs its name.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"targetDate\": \"2027-03-14\"}").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theRestBetweenItemsIsZeroToTenMinutesInHalfMinutes() {
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"restSeconds\": 90}").exchange()).bodyJson()
                .extractingPath("$.restSeconds").isEqualTo(90);
        // A PUT that leaves it out keeps it.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 40}").exchange()).bodyJson().extractingPath("$.restSeconds").isEqualTo(90);
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"restSeconds\": 0}").exchange()).hasStatusOk();
        for (int wrong : new int[] {-30, 45, 630}) {
            assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"usualMinutes\": 30, \"restSeconds\": " + wrong + "}").exchange())
                    .hasStatus(HttpStatus.BAD_REQUEST);
        }
    }

    @Test
    void aNewTuneStartsWithThePipersUsualLengthAndOldTunesKeepTheirs() {
        long before = id(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel A\", \"type\": \"REEL\"}").exchange());

        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"usualLengths\": {\"REEL\": 60}}").exchange()).hasStatusOk();
        // A PUT that leaves usualLengths out keeps them.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 40}").exchange()).bodyJson().extractingPath("$.usualLengths.REEL").isEqualTo(60);
        long after = id(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel B\", \"type\": \"REEL\"}").exchange());

        assertThat(mvc.get().uri("/tunes/" + before).exchange()).bodyJson().extractingPath("$.lengthSeconds").isEqualTo(50);
        assertThat(mvc.get().uri("/tunes/" + after).exchange()).bodyJson().extractingPath("$.lengthSeconds").isEqualTo(60);
        assertThat(mvc.get().uri("/tune-types").exchange()).bodyJson()
                .extractingPath("$[?(@.type == 'REEL')].defaultLengthSeconds").asArray().containsExactly(60);
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"usualLengths\": {\"PIOBAIREACHD\": 600}}").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aTuneRemembersItsParts() {
        long given = id(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel A\", \"type\": \"REEL\", \"lengthSeconds\": 75, \"parts\": 6}").exchange());
        long usual = id(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"6/8 March A\", \"type\": \"MARCH_6_8\"}").exchange());

        assertThat(mvc.get().uri("/tunes/" + given).exchange()).bodyJson().extractingPath("$.parts").isEqualTo(6);
        assertThat(mvc.get().uri("/tunes/" + usual).exchange()).bodyJson().extractingPath("$.parts").isEqualTo(4);
        assertThat(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel B\", \"type\": \"REEL\", \"parts\": 13}").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aNewPiobaireachdStartsWithThePipersOwnLengthForItsSize() {
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .extractingPath("$.piobaireachdLengths.MEDIUM").isEqualTo(720);
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"piobaireachdLengths\": {\"MEDIUM\": 900}}").exchange()).hasStatusOk();

        long tune = id(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Piobaireachd A\", \"type\": \"PIOBAIREACHD\", \"piobaireachdLength\": \"MEDIUM\"}")
                .exchange());

        assertThat(mvc.get().uri("/tunes/" + tune).exchange()).bodyJson().extractingPath("$.lengthSeconds").isEqualTo(900);
        assertThat(mvc.get().uri("/tune-types").exchange()).bodyJson()
                .extractingPath("$[?(@.type == 'PIOBAIREACHD')].lengthChoices[1].lengthSeconds").asArray()
                .containsExactly(900);
        // Short, medium and long stay in that order.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"piobaireachdLengths\": {\"SHORT\": 1000}}").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    private static long id(org.springframework.test.web.servlet.assertj.MvcTestResult created) {
        String location = created.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void theOpenApiDocsDescribeTheEndpoints() {
        assertThat(mvc.get().uri("/v3/api-docs").exchange()).bodyJson()
                .extractingPath("$.paths").asMap().containsKeys("/tunes", "/tunes/{id}", "/tune-names", "/settings");
    }

    @Test
    void advancedAndAFocusTuneAreKeptAndAFocusTuneStaysOneUntilChanged() {
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"advanced\": true}").exchange()).bodyJson()
                .extractingPath("$.advanced").isEqualTo(true);
        // A PUT that leaves advanced out keeps it.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 40}").exchange()).bodyJson().extractingPath("$.advanced").isEqualTo(true);

        var added = mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel A\", \"type\": \"REEL\", \"focus\": true}").exchange();
        assertThat(added).bodyJson().extractingPath("$.focus").isEqualTo(true);
        String location = added.getResponse().getHeader("Location");
        // Changed without saying: still a focus tune. Then turned off.
        assertThat(mvc.put().uri(location).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel A\", \"type\": \"REEL\", \"notes\": \"Crossing noises\"}").exchange())
                .bodyJson().extractingPath("$.focus").isEqualTo(true);
        assertThat(mvc.put().uri(location).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel A\", \"type\": \"REEL\", \"focus\": false}").exchange())
                .bodyJson().extractingPath("$.focus").isEqualTo(false);
        // A new tune isn't a focus tune unless it says so.
        assertThat(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel B\", \"type\": \"REEL\"}").exchange()).bodyJson()
                .extractingPath("$.focus").isEqualTo(false);
    }

    @Test
    void healthAnswersOnceTheDatabaseDoes() {
        assertThat(mvc.get().uri("/health").exchange()).hasStatusOk().bodyText().isEqualTo("ok");
    }
}
