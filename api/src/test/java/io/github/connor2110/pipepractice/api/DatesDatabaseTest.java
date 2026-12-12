package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Several dates to be ready for (builder note 54) through the API, stored in PostgreSQL: added,
 * changed and removed one at a time; the one in charge kept in settings for the release before; and
 * Tonight's report naming the next. Days are counted from today, so the tests hold whenever they
 * run. All data is made up.
 */
@DatabaseTest
class DatesDatabaseTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Europe/London"));

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private io.github.connor2110.pipepractice.api.account.AccountData accountData;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
    }

    @Test
    void datesAreAddedChangedAndRemovedOneAtATime() {
        MvcTestResult added = post("Spring competition", TODAY.plusDays(60));
        assertThat(added).hasStatus(HttpStatus.CREATED);
        String location = added.getResponse().getHeader("Location");
        post("  Winter   concert ", TODAY.plusDays(20));

        // Soonest first, the name stripped.
        assertThat(mvc.get().uri("/dates").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"name": "Winter   concert", "day": "%s", "version": 0},
                 {"name": "Spring competition", "day": "%s", "version": 0}]
                """.formatted(TODAY.plusDays(20), TODAY.plusDays(60)));

        assertThat(mvc.put().uri(location).header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                .content(json("Spring championship", TODAY.plusDays(61))).exchange()).bodyJson()
                .isLenientlyEqualTo("{\"name\": \"Spring championship\", \"version\": 1}");
        // A change made from the version before is refused: another device saved first.
        assertThat(mvc.put().uri(location).header("If-Match", "\"0\"").contentType(MediaType.APPLICATION_JSON)
                .content(json("Spring", TODAY.plusDays(61))).exchange()).hasStatus(HttpStatus.CONFLICT);

        assertThat(mvc.delete().uri(location).header("If-Match", "\"1\"").exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/dates").exchange()).bodyJson().extractingPath("$[*].name")
                .isEqualTo(List.of("Winter   concert"));
        assertThat(mvc.delete().uri(location).exchange()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aDateNeedsANameAndADayAndIsntKeptTwice() {
        assertThat(mvc.post().uri("/dates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"  \", \"day\": \"" + TODAY.plusDays(5) + "\"}").exchange())
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.post().uri("/dates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Winter competition\"}").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("a".repeat(101), TODAY.plusDays(5))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("  " + "a".repeat(100) + "  ", TODAY.plusDays(5))).hasStatus(HttpStatus.CREATED);

        assertThat(post("Winter competition", TODAY.plusDays(9))).hasStatus(HttpStatus.CREATED);
        // The same day and the same name bar case and spaces is the same date.
        assertThat(post("winter  Competition", TODAY.plusDays(9))).hasStatus(HttpStatus.BAD_REQUEST);
        // Another day, or another name, isn't.
        assertThat(post("Winter competition", TODAY.plusDays(10))).hasStatus(HttpStatus.CREATED);
        assertThat(post("Winter concert", TODAY.plusDays(9))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void fiftyDatesStillToComeIsTheMostButPastOnesDontCount() {
        jdbc.update("INSERT INTO ready_date (account_id, name, day) VALUES (1, 'Last year', ?)", TODAY.minusDays(300));
        for (int day = 1; day <= 50; day++) {
            assertThat(post("Date " + day, TODAY.plusDays(day))).hasStatus(HttpStatus.CREATED);
        }
        assertThat(post("One more", TODAY.plusDays(51))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theDateInChargeIsWhatSettingsShowsAndIsKeptInItsOldColumns() {
        // Today counts: a date today is in charge until it's over.
        post("Today's games", TODAY);
        post("Later games", TODAY.plusDays(40));
        jdbc.update("INSERT INTO ready_date (account_id, name, day) VALUES (1, 'Past games', ?)", TODAY.minusDays(1));
        long version = settingsVersion();

        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .isLenientlyEqualTo("{\"targetDate\": \"%s\", \"targetName\": \"Today's games\"}".formatted(TODAY));
        assertThat(oldColumns()).isEqualTo(Map.of("target_date", java.sql.Date.valueOf(TODAY), "target_name", "Today's games"));

        // Removing it hands over to the next, in the old columns too.
        long today = jdbc.queryForObject("SELECT id FROM ready_date WHERE name = 'Today''s games'", Long.class);
        mvc.delete().uri("/dates/" + today).exchange();
        assertThat(oldColumns().get("target_name")).isEqualTo("Later games");

        // A date changes nothing of the settings' own: a save on the Practice tab isn't refused.
        assertThat(settingsVersion()).isEqualTo(version);
        assertThat(mvc.put().uri("/settings").header("If-Match", "\"" + version + "\"")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 40, \"targetDate\": \"%s\", \"targetName\": \"Later games\"}"
                        .formatted(TODAY.plusDays(40)))
                .exchange()).hasStatusOk();
        assertThat(names()).containsExactly("Past games", "Later games");
    }

    @Test
    void anAppFromBeforeSeveralDatesAddsItsOneDateButNeverMovesTheDateInCharge() {
        // None in charge: its date is added.
        putSettings(TODAY.plusDays(30), "Winter competition");
        assertThat(names()).containsExactly("Winter competition");
        post("Spring competition", TODAY.plusDays(90));

        // The same one sent back changes nothing.
        putSettings(TODAY.plusDays(30), "Winter competition");
        assertThat(names()).containsExactly("Winter competition", "Spring competition");

        // Another one, or none, would change or remove the date in charge, which may have changed on
        // another device since it loaded: refused, nothing saved, and the piper reloads.
        assertThat(saveSettings(40, TODAY.plusDays(31), "Winter championship")).hasStatus(HttpStatus.CONFLICT);
        assertThat(saveSettings(40, null, null)).hasStatus(HttpStatus.CONFLICT);
        assertThat(names()).containsExactly("Winter competition", "Spring competition");
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson().extractingPath("$.usualMinutes").isEqualTo(30);
    }

    // drone's review of #171: the two ways a page loaded before several dates could undo another device's change.
    @Test
    void aStalePageCantUndoADateRemovedOrAddedOnAnotherDevice() {
        post("Winter competition", TODAY.plusDays(20));
        post("Spring competition", TODAY.plusDays(60));
        // A laptop loads Settings with Winter competition in charge; on the phone it's removed.
        long winter = jdbc.queryForObject("SELECT id FROM ready_date WHERE name = 'Winter competition'", Long.class);
        mvc.delete().uri("/dates/" + winter).exchange();
        // The laptop saves a new usual length, sending Winter competition back: refused, and Spring
        // competition isn't turned into it.
        assertThat(saveSettings(45, TODAY.plusDays(20), "Winter competition")).hasStatus(HttpStatus.CONFLICT);
        assertThat(names()).containsExactly("Spring competition");

        // A page loaded with no date, saving after one was added: the new date stays.
        assertThat(saveSettings(45, null, null)).hasStatus(HttpStatus.CONFLICT);
        assertThat(names()).containsExactly("Spring competition");
    }

    @Test
    void aPastDateMovedToComeCountsTowardsTheFifty() {
        jdbc.update("INSERT INTO ready_date (account_id, name, day) VALUES (1, 'Last year', ?)", TODAY.minusDays(300));
        for (int day = 1; day <= 50; day++) {
            post("Date " + day, TODAY.plusDays(day));
        }
        long past = jdbc.queryForObject("SELECT id FROM ready_date WHERE name = 'Last year'", Long.class);
        assertThat(mvc.put().uri("/dates/" + past).contentType(MediaType.APPLICATION_JSON)
                .content(json("Last year", TODAY.plusDays(60))).exchange()).hasStatus(HttpStatus.BAD_REQUEST);
        // A date already to come can still be moved.
        long first = jdbc.queryForObject("SELECT id FROM ready_date WHERE name = 'Date 1'", Long.class);
        assertThat(mvc.put().uri("/dates/" + first).contentType(MediaType.APPLICATION_JSON)
                .content(json("Date 1", TODAY.plusDays(70))).exchange()).hasStatusOk();
    }

    @Test
    void aStaleAppSendingBackADateAlreadyKeptChangesNothing() {
        // Its one date, from before this release, has passed (or another is nearer now): sent back
        // with a settings save, it's no change, not a second copy refused nor the date in charge moved.
        jdbc.update("INSERT INTO ready_date (account_id, name, day) VALUES (1, 'Last week''s games', ?)", TODAY.minusDays(7));
        post("Spring competition", TODAY.plusDays(60));
        putSettings(TODAY.minusDays(7), "Last week's games");
        post("Winter concert", TODAY.plusDays(10));
        putSettings(TODAY.plusDays(60), " spring  Competition ");
        assertThat(jdbc.queryForList("SELECT name || ' ' || day FROM ready_date ORDER BY day", String.class))
                .containsExactly("Last week's games " + TODAY.minusDays(7), "Winter concert " + TODAY.plusDays(10),
                        "Spring competition " + TODAY.plusDays(60));
    }

    @Test
    void theAppSinceSeveralDatesSavesSettingsWithoutTouchingTheDates() {
        post("Winter competition", TODAY.plusDays(30));
        // Read with the date in charge, which is then removed on the Dates tab...
        long winter = jdbc.queryForObject("SELECT id FROM ready_date", Long.class);
        mvc.delete().uri("/dates/" + winter).exchange();
        // ...and a save on the Practice tab sends back what it read: the date stays removed.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 40, \"targetDate\": \"%s\", \"targetName\": \"Winter competition\", "
                        .formatted(TODAY.plusDays(30)) + "\"datesSeparately\": true}")
                .exchange()).hasStatusOk();
        assertThat(names()).isEmpty();
        // Nor does it need a date and a name together.
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 40, \"targetDate\": null, \"targetName\": \"x\", \"datesSeparately\": true}")
                .exchange()).hasStatusOk();
        // And an answer never carries it.
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson().doesNotHavePath("$.datesSeparately");
    }

    @Test
    void tonightNamesTheDateInChargeAndTheNextInsideItsFortnight() {
        id(mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Made-up Reel\", \"type\": \"REEL\"}").exchange());
        long plan = id(mvc.post().uri("/session-plans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}").exchange());
        post("Christmas concert", TODAY.plusDays(8));
        post("Winter competition", TODAY.plusDays(5));
        post("Spring competition", TODAY.plusDays(60));

        assertThat(recommend(plan)).bodyJson().isLenientlyEqualTo("""
                {"dateReport": {"targetDate": "%s", "targetName": "Winter competition", "daysLeft": 5,
                                "nextDate": "%s", "nextName": "Christmas concert"}}
                """.formatted(TODAY.plusDays(5), TODAY.plusDays(8)));

        // With no date inside the fortnight after it, there's no next.
        jdbc.update("DELETE FROM ready_date WHERE name = 'Christmas concert'");
        assertThat(recommend(plan)).bodyJson().isLenientlyEqualTo("""
                {"dateReport": {"targetName": "Winter competition", "nextDate": null, "nextName": null}}""");
    }

    @Test
    void datesAreInTheDataDownloadAndGoWithTheAccount() {
        post("Winter competition", TODAY.plusDays(30));
        assertThat(mvc.get().uri("/account/data").exchange()).bodyJson()
                .extractingPath("$.datesToBeReadyFor[0].name").isEqualTo("Winter competition");

        // With sign-in on, Delete my account removes them (AccountData; the endpoint is in SignInDatabaseTest).
        accountData.delete(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ready_date", Integer.class)).isZero();
    }

    private MvcTestResult post(String name, LocalDate day) {
        return mvc.post().uri("/dates").contentType(MediaType.APPLICATION_JSON).content(json(name, day)).exchange();
    }

    private void putSettings(LocalDate day, String name) {
        String date = day == null ? "null" : "\"" + day + "\"";
        String named = name == null ? "null" : "\"" + name + "\"";
        assertThat(mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"targetDate\": " + date + ", \"targetName\": " + named + "}")
                .exchange()).hasStatusOk();
    }

    private MvcTestResult saveSettings(int minutes, LocalDate day, String name) {
        String date = day == null ? "null" : "\"" + day + "\"";
        String named = name == null ? "null" : "\"" + name + "\"";
        return mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": " + minutes + ", \"targetDate\": " + date + ", \"targetName\": " + named + "}")
                .exchange();
    }

    private MvcTestResult recommend(long plan) {
        return mvc.post().uri("/sessions/recommend").contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"" + TODAY + "\", \"sessionPlanId\": " + plan + "}").exchange();
    }

    private static String json(String name, LocalDate day) {
        return "{\"name\": \"" + name + "\", \"day\": \"" + day + "\"}";
    }

    private List<String> names() {
        return jdbc.queryForList("SELECT name FROM ready_date ORDER BY day", String.class);
    }

    private Map<String, Object> oldColumns() {
        return jdbc.queryForMap("SELECT target_date, target_name FROM settings WHERE account_id = 1");
    }

    private long settingsVersion() {
        mvc.get().uri("/settings").exchange();
        return jdbc.queryForObject("SELECT version FROM settings WHERE account_id = 1", Long.class);
    }

    private static long id(MvcTestResult result) {
        String location = result.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }
}
