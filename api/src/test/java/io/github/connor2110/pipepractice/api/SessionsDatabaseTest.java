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
 * A night's practice through the API, stored in PostgreSQL: recommend, start a session, tick tunes
 * as they are played, then progress, the streak and the rotation. All data is made up.
 */
@DatabaseTest
class SessionsDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long march1;
    private long strathspey1;
    private long reel1;
    private long reelB;
    private long piobaireachd;
    private long planA;
    private long planB;

    private MvcTestResult post(String uri, String json) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private static long id(MvcTestResult created) {
        String location = created.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    private long tune(String name, String type, String more) {
        return id(post("/tunes", "{\"name\": \"" + name + "\", \"type\": \"" + type + "\"" + more + "}"));
    }

    @BeforeEach
    void aSmallRepertoire() {
        Tables.empty(jdbc);
        march1 = tune("2/4 March A", "MARCH_2_4", "");
        tune("2/4 March B", "MARCH_2_4", "");
        strathspey1 = tune("Strathspey A", "STRATHSPEY", "");
        tune("Strathspey B", "STRATHSPEY", "");
        reel1 = tune("Reel A", "REEL", "");
        reelB = tune("Reel B", "REEL", "");
        piobaireachd = tune("Piobaireachd A", "PIOBAIREACHD", ", \"piobaireachdLength\": \"SHORT\"");
        planA = id(post("/session-plans", """
                {"name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "msr", "count": 2},
                                              {"kind": "TYPE", "type": "PIOBAIREACHD"}]}
                """));
        planB = id(post("/session-plans", """
                {"name": "Plan B", "blocks": [{"kind": "TYPE", "type": "REEL", "size": 2}]}
                """));
    }

    @Test
    void recommendsTheFirstPlanWithTheTunesChosen() {
        var result = post("/sessions/recommend", "{\"date\": \"2026-12-05\"}");

        assertThat(result).hasStatusOk();
        // Two MSRs and a piobaireachd (870 seconds), and a 2-minute rest after each of the first two.
        assertThat(result).bodyJson().isLenientlyEqualTo("""
                {"plan": {"id": %d, "name": "Plan A"}, "lengthSeconds": 1800, "totalSeconds": 1110, "restSeconds": 120,
                 "items": [
                   {"kind": "FORMAT", "format": "msr", "name": "MSR",
                    "tunes": [{"id": %d, "name": "2/4 March A"}, {"id": %d}, {"id": %d}]},
                   {"kind": "FORMAT", "format": "msr"},
                   {"kind": "TYPE", "type": "PIOBAIREACHD", "lengthSeconds": 420}
                 ],
                 "suggestion": null, "dateReport": null, "dateReportAsPlanned": null,
                 "streaks": {"current": 0, "longest": 0}}
                """.formatted(planA, march1, strathspey1, reel1));
    }

    @Test
    void logsAsYouGoAndTheNextNightMovesOn() {
        var started = post("/sessions", """
                {"date": "2026-12-05", "lengthMinutes": 30, "sessionPlanId": %d, "items": [
                  {"tunes": [{"tuneId": %d, "played": false}, {"tuneId": %d, "played": false},
                             {"tuneId": %d, "played": false}]}
                ]}
                """.formatted(planA, march1, strathspey1, reel1));
        assertThat(started).hasStatus(HttpStatus.CREATED);
        long session = id(started);

        // The march is ticked; the piper stops there.
        var ticked = mvc.patch().uri("/sessions/" + session + "/items/0/tunes/0")
                .contentType(MediaType.APPLICATION_JSON).content("{\"played\": true}").exchange();
        assertThat(ticked).bodyJson().extractingPath("$.items[0].tunes[*].played").asArray()
                .containsExactly(true, false, false);

        var progress = mvc.get().uri("/progress").param("date", "2026-12-06").exchange();
        assertThat(progress).bodyJson().isLenientlyEqualTo("""
                {"streaks": {"current": 1, "longest": 1}, "nextPlan": {"id": %d, "name": "Plan B"}}
                """.formatted(planB));
        assertThat(progress).bodyJson().extractingPath("$.tunes[0]").isEqualTo(
                java.util.Map.of("id", (int) march1, "name", "2/4 March A", "type", "MARCH_2_4", "inRotation", true,
                        "plays", 1, "lastPlayed", "2026-12-05", "behind", false));
        // One play short isn't enough for the "Behind" tag, which needs two.
        assertThat(progress).bodyJson().extractingPath("$.tunes[1].behind").isEqualTo(false);
        assertThat(post("/sessions/recommend", "{\"date\": \"2026-12-06\"}")).bodyJson()
                .extractingPath("$.plan.name").isEqualTo("Plan B");
    }

    @Test
    void withRestsOffTheTotalIsTheItemsAlone() {
        mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"restSeconds\": 0}").exchange();

        assertThat(post("/sessions/recommend", "{\"date\": \"2026-12-05\"}")).bodyJson()
                .isLenientlyEqualTo("{\"totalSeconds\": 870, \"restSeconds\": 0}");
    }

    @Test
    void aShortNightSuggestsWholeItemsToDropNamingTheirBlocks() {
        // Two MSRs (about 3:45 each), a 7-minute piobaireachd and 2-minute rests between them in
        // 13 minutes: one MSR goes, leaving 12:45.
        var result = post("/sessions/recommend", "{\"date\": \"2026-12-05\", \"minutes\": 13}");

        assertThat(result).bodyJson().extractingPath("$.suggestion.changes").isEqualTo(
                java.util.List.of(java.util.Map.of("blockIndex", 0, "from", 2, "to", 1)));
    }

    @Test
    void fillsInAnAddedItemAndReplacesARemovedOne() {
        String tonight = """
                [{"kind": "FORMAT", "format": "msr", "tunes": [{"id": %d}, {"id": %d}, {"id": %d}]}]
                """.formatted(march1, strathspey1, reel1);

        var filled = post("/sessions/recommend/fill",
                "{\"date\": \"2026-12-05\", \"items\": " + tonight + ", \"kind\": \"FORMAT\", \"format\": \"msr\"}");
        var replaced = post("/sessions/recommend/replace",
                "{\"date\": \"2026-12-05\", \"items\": " + tonight + ", \"index\": 0}");

        assertThat(filled).bodyJson().extractingPath("$.item.tunes[*].name").asArray()
                .containsExactly("2/4 March B", "Strathspey B", "Reel B");
        assertThat(replaced).bodyJson().extractingPath("$.item.tunes[*].name").asArray()
                .containsExactly("2/4 March B", "Strathspey B", "Reel B");
    }

    @Test
    void aDeletedTuneLeavesTheRepertoireButItsNightsStillCount() {
        post("/sessions", """
                {"date": "2026-12-05", "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}
                """.formatted(piobaireachd));

        assertThat(mvc.delete().uri("/tunes/" + piobaireachd).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri("/tunes/" + piobaireachd).exchange()).hasStatus(HttpStatus.NOT_FOUND);
        var progress = mvc.get().uri("/progress").param("date", "2026-12-05").exchange();
        assertThat(progress).bodyJson().extractingPath("$.tunes[*].id").asArray().doesNotContain((int) piobaireachd);
        assertThat(progress).bodyJson().extractingPath("$.streaks.current").isEqualTo(1);
        assertThat(mvc.get().uri("/sessions").param("from", "2026-12-05").param("to", "2026-12-05").exchange())
                .bodyJson().extractingPath("$.length()").isEqualTo(1);
    }

    @Test
    void aSessionCanStillBeCorrectedAfterItsTuneAndSetAreDeleted() {
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reel1 + ", " + strathspey1 + "]}"));
        long session = id(post("/sessions", """
                {"date": "2026-12-05", "items": [{"fixedSetId": %d, "tunes": [{"tuneId": %d, "played": true},
                  {"tuneId": %d, "played": true}]}, {"tunes": [{"tuneId": %d, "played": false}]}]}
                """.formatted(set, reel1, strathspey1, piobaireachd)));
        assertThat(mvc.delete().uri("/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.delete().uri("/tunes/" + piobaireachd).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        // The end-of-night correction sends every item back, deleted tune and set included.
        var corrected = mvc.put().uri("/sessions/" + session + "/items").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        [{"fixedSetId": %d, "tunes": [{"tuneId": %d, "played": true}, {"tuneId": %d, "played": false}]},
                         {"tunes": [{"tuneId": %d, "played": true}]}]
                        """.formatted(set, reel1, strathspey1, piobaireachd)).exchange();
        assertThat(corrected).hasStatusOk();
        // A deleted tune can't be brought into another session.
        assertThat(post("/sessions", """
                {"date": "2026-12-06", "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}
                """.formatted(piobaireachd))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aTuneOrSetTheLogNeverMentionsIsRemovedOutright() {
        long reel = tune("Reel B", "REEL", "");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reel + "]}"));

        assertThat(mvc.delete().uri("/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.delete().uri("/tunes/" + reel).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM tune WHERE id = ?", Integer.class, reel)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fixed_set WHERE id = ?", Integer.class, set)).isZero();
    }

    @Test
    void aTuneStillInADeletedSetCanBeDeleted() {
        long reel = tune("Reel B", "REEL", "");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reel1 + ", " + reel + "]}"));
        // The set is played, with only its first tune: the log never mentions Reel B.
        post("/sessions", """
                {"date": "2026-12-05", "items": [{"fixedSetId": %d, "tunes": [{"tuneId": %d, "played": true}]}]}
                """.formatted(set, reel1));
        assertThat(mvc.delete().uri("/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.delete().uri("/tunes/" + reel).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/tunes/" + reel).exchange()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void aDeletedSetLeavesTheRepertoireButItsNightsStillCount() {
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reel1 + "]}"));
        post("/sessions", """
                {"date": "2026-12-05", "items": [{"fixedSetId": %d, "tunes": [{"tuneId": %d, "played": true}]}]}
                """.formatted(set, reel1));

        assertThat(mvc.delete().uri("/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(0);
        assertThat(mvc.get().uri("/progress").param("date", "2026-12-05").exchange()).bodyJson()
                .extractingPath("$.streaks.current").isEqualTo(1);
    }

    @Test
    void theCalendarMarksTheDatesTheStreakCounts() {
        for (String[] night : new String[][] {{"2026-11-28", "true"}, {"2026-12-02", "true"}, {"2026-12-03", "false"},
                {"2026-12-05", "true"}, {"2026-12-09", "true"}}) {
            post("/sessions", """
                    {"date": "%s", "sessionPlanId": %d, "items": [{"tunes": [{"tuneId": %d, "played": %s}]}]}
                    """.formatted(night[0], planA, reel1, night[1]));
        }

        // December up to the 6th: the 3rd was logged with nothing played, the 9th hasn't come.
        assertThat(mvc.get().uri("/progress/calendar").param("date", "2026-12-06").exchange()).bodyJson()
                .isStrictlyEqualTo("""
                        {"month": "2026-12", "practised": ["2026-12-02", "2026-12-05"], "firstPractised": "2026-11-28"}
                        """);
        assertThat(mvc.get().uri("/progress/calendar").param("date", "2026-12-06").param("month", "2026-11").exchange())
                .bodyJson().extractingPath("$.practised").asArray().containsExactly("2026-11-28");
    }

    @Test
    void sessionsAfterTheDateAskedAboutAreLeftOut() {
        post("/sessions", """
                {"date": "2026-12-10", "sessionPlanId": %d, "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}
                """.formatted(planA, reel1));

        assertThat(post("/sessions/recommend", "{\"date\": \"2026-12-05\"}")).bodyJson()
                .extractingPath("$.plan.name").isEqualTo("Plan A");
        assertThat(mvc.get().uri("/sessions").param("from", "2026-12-01").param("to", "2026-12-31").exchange())
                .bodyJson().extractingPath("$.length()").isEqualTo(1);
    }

    @Test
    void inTheFortnightBeforeADateItSaysWhatStillNeedsAPlay() {
        mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"targetDate\": \"2026-12-12\", \"targetName\": \"Winter competition\"}")
                .exchange();

        var result = post("/sessions/recommend", "{\"date\": \"2026-12-05\", \"sessionPlanId\": " + planB + "}");

        assertThat(result).bodyJson().isLenientlyEqualTo("""
                {"dateReport": {"targetDate": "2026-12-12", "targetName": "Winter competition", "daysLeft": 7,
                                "fitsInTimeLeft": true}}
                """);
        // Plan B is only reels: everything else is offered, a group per type.
        assertThat(result).bodyJson().extractingPath("$.dateReport.offeredAdditions[*].type").asArray()
                .containsExactly("MARCH_2_4", "STRATHSPEY", "PIOBAIREACHD");
        // With no length suggestion, the report for the plan as planned is the same.
        assertThat(result).bodyJson().extractingPath("$.dateReportAsPlanned.offeredAdditions[*].type").asArray()
                .containsExactly("MARCH_2_4", "STRATHSPEY", "PIOBAIREACHD");
    }

    @Test
    void aRepeatedStartWithTheSameKeyGetsTheSessionAlreadyLogged() {
        String body = """
                {"date": "2026-12-05", "lengthMinutes": 30, "sessionPlanId": %d, "items": [
                  {"tunes": [{"tuneId": %d, "played": true}]}
                ]}
                """.formatted(planA, march1);
        var first = mvc.post().uri("/sessions").header("Idempotency-Key", "made-up-key-1")
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
        var again = mvc.post().uri("/sessions").header("Idempotency-Key", "made-up-key-1")
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
        var another = mvc.post().uri("/sessions").header("Idempotency-Key", "made-up-key-2")
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();

        assertThat(first).hasStatus(HttpStatus.CREATED);
        assertThat(again).hasStatusOk();
        assertThat(again).bodyJson().extractingPath("$.id").isEqualTo((int) id(first));
        assertThat(another).hasStatus(HttpStatus.CREATED);
        // Without a key, each start is a new session, as before.
        assertThat(post("/sessions", body)).hasStatus(HttpStatus.CREATED);
        assertThat(post("/sessions", body)).hasStatus(HttpStatus.CREATED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM practice_session", Integer.class)).isEqualTo(4);
    }

    @Test
    void anIdempotencyKeyThatIsTooLongIsRefused() {
        var result = mvc.post().uri("/sessions").header("Idempotency-Key", "k".repeat(65))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"date": "2026-12-05", "items": []}
                        """).exchange();
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM practice_session", Integer.class)).isZero();
    }

    @Test
    void aFocusTuneComesUpMoreOnlyWhileAdvancedIsOn() {
        long oneReel = id(post("/session-plans", """
                {"name": "One reel", "blocks": [{"kind": "TYPE", "type": "REEL", "size": 1}]}
                """));
        // Reel A twice, then Reel B once: Reel B is behind, unless Reel A's plays count half.
        for (String[] night : new String[][] {{"2026-12-01", "A"}, {"2026-12-02", "A"}, {"2026-12-03", "B"}}) {
            long reel = "A".equals(night[1]) ? reel1 : reelB;
            assertThat(post("/sessions", """
                    {"date": "%s", "lengthMinutes": 30, "sessionPlanId": %d,
                     "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}
                    """.formatted(night[0], oneReel, reel))).hasStatus(HttpStatus.CREATED);
        }
        assertThat(mvc.put().uri("/tunes/" + reel1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Reel A\", \"type\": \"REEL\", \"focus\": true}").exchange()).hasStatusOk();
        String tonight = "{\"date\": \"2026-12-05\", \"sessionPlanId\": " + oneReel + "}";

        // Advanced off: an even share, so Reel B.
        assertThat(post("/sessions/recommend", tonight)).bodyJson()
                .extractingPath("$.items[0].tunes[0].name").isEqualTo("Reel B");

        mvc.put().uri("/settings").contentType(MediaType.APPLICATION_JSON)
                .content("{\"usualMinutes\": 30, \"advanced\": true}").exchange();
        // Advanced on: two plays of a focus tune weigh as one, level with Reel B's one; then the
        // longest since last played, Reel A.
        assertThat(post("/sessions/recommend", tonight)).bodyJson()
                .extractingPath("$.items[0].tunes[0].name").isEqualTo("Reel A");
    }
}
