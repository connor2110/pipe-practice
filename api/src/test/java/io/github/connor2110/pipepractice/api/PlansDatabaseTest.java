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

/** Formats, fixed sets and session plans through the API, stored in PostgreSQL. All data is made up. */
@DatabaseTest
class PlansDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private io.github.connor2110.pipepractice.api.session.PracticeData practice;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
    }

    private MvcTestResult post(String uri, String json) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private MvcTestResult put(String uri, String json) {
        return mvc.put().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private long id(MvcTestResult created) {
        String location = created.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    private long tune(String name, String type) {
        return id(post("/tunes", "{\"name\": \"" + name + "\", \"type\": \"" + type + "\"}"));
    }

    @Test
    void formatsListTheBuiltInOnesThenTheOwn() {
        var added = post("/formats", """
                {"name": "Slow air and jig", "slots": ["SLOW_AIR", "JIG_6_8"]}
                """);
        assertThat(added).hasStatus(HttpStatus.CREATED);

        assertThat(mvc.get().uri("/formats").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"id": "msr", "name": "MSR", "slots": ["MARCH_2_4", "STRATHSPEY", "REEL"], "builtIn": true},
                 {"id": "hornpipe-and-jig", "builtIn": true},
                 {"id": "%d", "name": "Slow air and jig", "slots": ["SLOW_AIR", "JIG_6_8"], "builtIn": false}]
                """.formatted(id(added)));
    }

    @Test
    void aFixedSetKeepsItsTunesInOrderAndKnowsItsLength() {
        long air = tune("Slow Air A", "SLOW_AIR");
        long jig = tune("Jig A", "JIG_6_8");

        var added = post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + jig + ", " + air + "]}");

        assertThat(added).hasStatus(HttpStatus.CREATED);
        assertThat(added).bodyJson().isLenientlyEqualTo("""
                {"name": "Practice Medley", "tuneIds": [%d, %d], "inRotation": true, "lengthSeconds": 170}
                """.formatted(jig, air));
        assertThat(post("/fixed-sets", "{\"name\": \"Bad\", \"tuneIds\": [999]}"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail").isEqualTo("No tune with id 999");
    }

    @Test
    void changingASetWithoutItsRotationFlagKeepsItPaused() {
        long reel = tune("Reel A", "REEL");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reel + "], \"inRotation\": false}"));

        assertThat(put("/fixed-sets/" + set, "{\"name\": \"Renamed Medley\", \"tuneIds\": [" + reel + "]}"))
                .bodyJson().extractingPath("$.inRotation").isEqualTo(false);
    }

    @Test
    void anArchivedTuneKeepsItsPlaceInItsSetsWhichArePlayedWithoutIt() {
        long reelA = tune("Reel A", "REEL");
        long reelB = tune("Reel B", "REEL");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reelA + ", " + reelB + "]}"));

        assertThat(mvc.post().uri("/archive/tunes/" + reelA).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        // Kept in its place, shown as archived; the set's length is Reel B's alone.
        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"tuneIds": [%d, %d], "lengthSeconds": 50, "archivedTunes": [{"id": %d, "name": "Reel A"}]}]
                """.formatted(reelA, reelB, reelA));
        assertThat(practice.asOf(java.time.LocalDate.of(2026, 12, 8)).repertoire().fixedSet(String.valueOf(set))
                .orElseThrow().tuneIds()).containsExactly(String.valueOf(reelB));

        assertThat(mvc.post().uri("/archive/tunes/" + reelA + "/restore").exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"tuneIds": [%d, %d], "lengthSeconds": 100, "archivedTunes": []}]""".formatted(reelA, reelB));
    }

    @Test
    void aSetCantBeSavedWithANewlyAddedArchivedTuneOrWithOnlyArchivedTunes() {
        long reelA = tune("Reel A", "REEL");
        long reelB = tune("Reel B", "REEL");
        long reelC = tune("Reel C", "REEL");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reelA + ", " + reelB + "]}"));
        mvc.post().uri("/archive/tunes/" + reelA).exchange();
        mvc.post().uri("/archive/tunes/" + reelC).exchange();

        // Archived tunes can't be newly put in a set, new or changed.
        assertThat(post("/fixed-sets", "{\"name\": \"New Medley\", \"tuneIds\": [" + reelB + ", " + reelC + "]}"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail").asString()
                .contains("Reel C is archived");
        assertThat(put("/fixed-sets/" + set, "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reelA + ", " + reelB
                + ", " + reelC + "]}")).hasStatus(HttpStatus.BAD_REQUEST);
        // Nor can a set be left with only archived ones (drone, #115): the engine would get an empty set.
        assertThat(put("/fixed-sets/" + set, "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reelA + "]}"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail").asString()
                .contains("Every tune in the set is archived");
        // One already in the set keeps its place through an edit, and recommendations still work.
        assertThat(put("/fixed-sets/" + set, "{\"name\": \"Renamed Medley\", \"tuneIds\": [" + reelB + ", " + reelA + "]}"))
                .hasStatusOk();
        assertThat(mvc.get().uri("/progress").param("date", "2026-12-08").exchange()).hasStatusOk();
    }

    @Test
    void theLastTuneLeftInASetCantBeArchived() {
        long reelA = tune("Reel A", "REEL");
        long reelB = tune("Reel B", "REEL");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reelA + ", " + reelB + "]}"));
        mvc.post().uri("/archive/tunes/" + reelA).exchange();

        var refused = mvc.post().uri("/archive/tunes/" + reelB).exchange();

        assertThat(refused).hasStatus(HttpStatus.CONFLICT);
        assertThat(refused).bodyJson().extractingPath("$.detail").asString().contains("only tune left in Practice Medley");
        // Archive the set, and its last tune can go too; the set can't come back with none of its tunes.
        assertThat(mvc.post().uri("/archive/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.post().uri("/archive/tunes/" + reelB).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.post().uri("/archive/fixed-sets/" + set + "/restore").exchange()).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").asString().contains("restore one of them first");
        mvc.post().uri("/archive/tunes/" + reelB + "/restore").exchange();
        assertThat(mvc.post().uri("/archive/fixed-sets/" + set + "/restore").exchange()).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void aPlanHoldsEveryKindOfBlockInOrder() {
        long reel = tune("Reel A", "REEL");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reel + "]}"));

        var added = post("/session-plans", """
                {"name": "Plan A", "blocks": [
                  {"kind": "TYPE", "type": "MARCH_3_4", "size": 3},
                  {"kind": "FORMAT", "format": "msr", "count": 2, "label": null, "minutes": null},
                  {"kind": "ANY_FIXED_SET"},
                  {"kind": "FIXED_SET", "fixedSetId": %d},
                  {"kind": "TYPE", "type": "PIOBAIREACHD"}
                ]}
                """.formatted(set));

        assertThat(added).hasStatus(HttpStatus.CREATED);
        assertThat(mvc.get().uri("/session-plans/" + id(added)).exchange()).bodyJson().isStrictlyEqualTo("""
                {"id": %d, "name": "Plan A", "rotationOrder": 1, "blocks": [
                  {"kind": "TYPE", "format": null, "type": "MARCH_3_4", "size": 3, "fixedSetId": null, "count": 1, "label": null, "minutes": null},
                  {"kind": "FORMAT", "format": "msr", "type": null, "size": null, "fixedSetId": null, "count": 2, "label": null, "minutes": null},
                  {"kind": "ANY_FIXED_SET", "format": null, "type": null, "size": null, "fixedSetId": null, "count": 1, "label": null, "minutes": null},
                  {"kind": "FIXED_SET", "format": null, "type": null, "size": null, "fixedSetId": %d, "count": 1, "label": null, "minutes": null},
                  {"kind": "TYPE", "format": null, "type": "PIOBAIREACHD", "size": 1, "fixedSetId": null, "count": 1, "label": null, "minutes": null}
                ], "version": 0}
                """.formatted(id(added), set));
    }

    @Test
    void anOwnFormatIsNamedByItsIdExactly() {
        long format = id(post("/formats", "{\"name\": \"Air and jig\", \"slots\": [\"SLOW_AIR\", \"JIG_6_8\"]}"));

        // "07" for format 7 would be stored as typed and never match the engine's "7".
        for (String spelling : new String[] {"0" + format, "+" + format, " " + format}) {
            assertThat(post("/session-plans", """
                    {"name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "%s"}]}
                    """.formatted(spelling))).hasStatus(HttpStatus.BAD_REQUEST);
        }
        assertThat(post("/session-plans", """
                {"name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "%d"}]}
                """.formatted(format))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void aBlockMustNameThingsThatExist() {
        assertThat(post("/session-plans", """
                {"name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "polka"}]}
                """)).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail")
                .isEqualTo("No format with id polka");
        assertThat(post("/session-plans", """
                {"name": "Plan A", "blocks": [{"kind": "FIXED_SET", "fixedSetId": 42}]}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void whatAPlanUsesCantBeArchivedAndAPlanCantUseWhatIsArchived() {
        long format = id(post("/formats", "{\"name\": \"Air and jig\", \"slots\": [\"SLOW_AIR\", \"JIG_6_8\"]}"));
        long reel = tune("Reel A", "REEL");
        long set = id(post("/fixed-sets", "{\"name\": \"Practice Medley\", \"tuneIds\": [" + reel + "]}"));
        post("/session-plans", """
                {"name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "%d"}, {"kind": "FIXED_SET", "fixedSetId": %d}]}
                """.formatted(format, set));

        assertThat(mvc.post().uri("/archive/formats/" + format).exchange()).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").asString().contains("Plan A");
        assertThat(mvc.post().uri("/archive/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.CONFLICT);

        // An archived plan uses nothing: archived too, they then can't go in a plan until restored.
        long plan = jdbc.queryForObject("SELECT id FROM session_plan", Long.class);
        assertThat(mvc.post().uri("/archive/plans/" + plan).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.post().uri("/archive/formats/" + format).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.post().uri("/archive/fixed-sets/" + set).exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(post("/session-plans", """
                {"name": "Plan B", "blocks": [{"kind": "FIXED_SET", "fixedSetId": %d}]}""".formatted(set)))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail").asString()
                .contains("Practice Medley is archived");
        assertThat(post("/session-plans", """
                {"name": "Plan B", "blocks": [{"kind": "FORMAT", "format": "%d"}]}""".formatted(format)))
                .hasStatus(HttpStatus.BAD_REQUEST);

        // Nor can Plan A be restored while they're archived (drone, #115): every recommendation would fail.
        assertThat(mvc.post().uri("/archive/plans/" + plan + "/restore").exchange()).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").asString()
                .contains("Plan A uses the format Air and jig and the fixed set Practice Medley, archived");
        assertThat(mvc.get().uri("/progress").param("date", "2026-12-08").exchange()).hasStatusOk();
        mvc.post().uri("/archive/formats/" + format + "/restore").exchange();
        assertThat(mvc.post().uri("/archive/plans/" + plan + "/restore").exchange()).hasStatus(HttpStatus.CONFLICT)
                .bodyJson().extractingPath("$.detail").asString().isEqualTo(
                        "Plan A uses the fixed set Practice Medley, archived: restore it first");
        mvc.post().uri("/archive/fixed-sets/" + set + "/restore").exchange();
        assertThat(mvc.post().uri("/archive/plans/" + plan + "/restore").exchange()).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/session-plans").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .containsExactly("Plan A");
    }

    @Test
    void newPlansGoAtTheEndOfTheRotationAndCanBeReordered() {
        long a = id(post("/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        long b = id(post("/session-plans", "{\"name\": \"Plan B\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        long c = id(post("/session-plans", "{\"name\": \"Plan C\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));

        var reordered = put("/session-plans/order", "{\"planIds\": [" + c + ", " + a + ", " + b + "]}");

        assertThat(reordered).hasStatusOk();
        assertThat(mvc.get().uri("/session-plans").exchange()).bodyJson().extractingPath("$[*].name")
                .asArray().containsExactly("Plan C", "Plan A", "Plan B");
        assertThat(put("/session-plans/order", "{\"planIds\": [" + c + ", " + a + "]}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aTimedBlockIsKeptAndRecommendedWithNoTunes() {
        tune("Reel A", "REEL");
        var added = post("/session-plans", """
                {"name": "Warm up first", "blocks": [
                  {"kind": "TIMED", "label": "  Doublings  ", "minutes": 5},
                  {"kind": "TYPE", "type": "REEL"}
                ]}
                """);
        assertThat(added).hasStatus(HttpStatus.CREATED);
        assertThat(added).bodyJson().isLenientlyEqualTo("""
                {"blocks": [{"kind": "TIMED", "label": "Doublings", "minutes": 5, "count": 1, "type": null},
                            {"kind": "TYPE", "type": "REEL", "label": null, "minutes": null}]}
                """);

        var tonight = post("/sessions/recommend", "{\"date\": \"2026-12-05\", \"sessionPlanId\": " + id(added) + "}");
        assertThat(tonight).bodyJson().isLenientlyEqualTo("""
                {"items": [{"kind": "TIMED", "name": "Doublings", "tunes": [], "lengthSeconds": 300},
                           {"kind": "TYPE", "type": "REEL"}],
                 "totalSeconds": 470}
                """);
    }

    @Test
    void aTimedBlockNeedsANameAndMinutesAndNothingElse() {
        assertThat(post("/session-plans", """
                {"name": "P", "blocks": [{"kind": "TIMED", "label": "Warm-up"}]}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/session-plans", """
                {"name": "P", "blocks": [{"kind": "TIMED", "label": " ", "minutes": 5}]}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/session-plans", """
                {"name": "P", "blocks": [{"kind": "TIMED", "label": "Warm-up", "minutes": 61}]}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/session-plans", """
                {"name": "P", "blocks": [{"kind": "TIMED", "label": "Warm-up", "minutes": 5, "type": "REEL"}]}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/session-plans", """
                {"name": "P", "blocks": [{"kind": "TYPE", "type": "REEL", "label": "Warm-up"}]}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
