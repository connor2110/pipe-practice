package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.api.archive.Archive;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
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
 * More of what a piper can do through the assistant (builder note 33): archiving and restoring,
 * the plans' order, and settings. Each is proposed, saves nothing until the piper's yes, and has
 * Undo. All data is made up.
 */
@DatabaseTest
class AssistantChangesDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PiperChanges changes;

    @Autowired
    private io.github.connor2110.pipepractice.api.assistant.SetFormatChanges setsAndFormats;

    @Autowired
    private io.github.connor2110.pipepractice.api.assistant.LogChanges log;

    @Autowired
    private io.github.connor2110.pipepractice.api.assistant.TonightChanges tonight;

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

    private long tune(String name) {
        return id(send("POST", "/tunes", "{\"name\": \"" + name + "\", \"type\": \"REEL\"}"));
    }

    private MvcTestResult yes(Object proposalId) {
        return send("POST", "/assistant/proposals/" + proposalId + "/apply", "{}");
    }

    private MvcTestResult undo(Object proposalId) {
        return send("POST", "/assistant/proposals/" + proposalId + "/undo", "{}");
    }

    private List<String> inUse() {
        return jdbc.queryForList("SELECT name FROM tune WHERE NOT archived ORDER BY id", String.class);
    }

    @Test
    void archivingIsProposedNamedAndDoneOnAYesAndUndoRestores() {
        long reelA = tune("Made-up Reel A");
        long reelB = tune("Made-up Reel B");
        tune("Made-up Reel C");

        var proposal = changes.proposeArchive(true, List.of(Map.entry(Archive.Kind.TUNE, reelA),
                Map.entry(Archive.Kind.TUNE, reelB), Map.entry(Archive.Kind.TUNE, reelA)));
        assertThat(proposal.kind()).isEqualTo("ARCHIVE");
        assertThat(proposal.change().title()).isEqualTo("To archive");
        assertThat(proposal.change().action()).isEqualTo("Archive 2 things");
        assertThat(proposal.change().lines()).extracting(PiperChanges.Line::name)
                .containsExactly("Made-up Reel A", "Made-up Reel B");
        // The dry run changed nothing.
        assertThat(inUse()).hasSize(3);

        assertThat(yes(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Archived 2 things.");
        assertThat(inUse()).containsExactly("Made-up Reel C");

        // Undo restores them; Restore proposed later is the same in reverse.
        assertThat(undo(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Restored 2 things again.");
        assertThat(inUse()).hasSize(3);
    }

    @Test
    void anArchiveTheRulesRefuseIsRefusedWhenProposedWithTheReason() {
        long reelA = tune("Made-up Reel A");
        long reelB = tune("Made-up Reel B");
        send("POST", "/fixed-sets", "{\"name\": \"Made-up Medley\", \"tuneIds\": [" + reelA + ", " + reelB + "]}");

        // Each alone is fine; together they'd empty the set, so it's refused, and nothing is archived.
        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposeArchive(true, List.of(
                Map.entry(Archive.Kind.TUNE, reelA), Map.entry(Archive.Kind.TUNE, reelB))))
                .withMessageContaining("only tune left in Made-up Medley");
        assertThat(inUse()).hasSize(2);
        // Archived already, or another piper's (not found): refused too.
        changes.proposeArchive(true, List.of(Map.entry(Archive.Kind.TUNE, reelA)));
        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposeArchive(false,
                List.of(Map.entry(Archive.Kind.TUNE, reelB)))).withMessageContaining("in use already");
        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposeArchive(true,
                List.of(Map.entry(Archive.Kind.PLAN, 999L)))).withMessageContaining("No plan with id 999");
    }

    @Test
    void restoringASetAndItsTuneIsDoneInTheOrderTheRulesNeed() {
        long reel = tune("Made-up Reel A");
        long set = id(send("POST", "/fixed-sets", "{\"name\": \"Made-up Medley\", \"tuneIds\": [" + reel + "]}"));
        var archived = changes.proposeArchive(true, List.of(Map.entry(Archive.Kind.TUNE, reel),
                Map.entry(Archive.Kind.FIXED_SET, set)));
        // The set first, then its last tune.
        assertThat(yes(archived.id())).hasStatusOk();

        var restored = changes.proposeArchive(false, List.of(Map.entry(Archive.Kind.FIXED_SET, set),
                Map.entry(Archive.Kind.TUNE, reel)));
        assertThat(restored.change().title()).isEqualTo("To restore");
        assertThat(yes(restored.id())).hasStatusOk();
        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(1);
    }

    @Test
    void thePlansCanBeReorderedOnAYesAndUndoPutsTheOldOrderBack() {
        long a = id(send("POST", "/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));
        long b = id(send("POST", "/session-plans", "{\"name\": \"Plan B\", \"blocks\": [{\"kind\": \"FORMAT\", \"format\": \"msr\"}]}"));

        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposePlanOrder(List.of(b)))
                .withMessageContaining("every plan's id");
        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposePlanOrder(List.of(a, b)))
                .withMessageContaining("in that order already");
        var proposal = changes.proposePlanOrder(List.of(b, a));
        assertThat(proposal.change().lines()).containsExactly(new PiperChanges.Line("Plan B", "2nd", "1st"),
                new PiperChanges.Line("Plan A", "1st", "2nd"));

        assertThat(yes(proposal.id())).hasStatusOk();
        assertThat(mvc.get().uri("/session-plans").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .containsExactly("Plan B", "Plan A");
        assertThat(undo(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("Put the plans back in their old order.");
        assertThat(mvc.get().uri("/session-plans").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .containsExactly("Plan A", "Plan B");
    }

    @Test
    void settingsAreChangedOnAYesAndUndoPutsThemBackUnlessChangedSince() {
        var proposal = changes.proposeSettings(new PiperChanges.SettingsAsked(45, 60, LocalDate.of(2027, 3, 6),
                "Made-up Contest", false, null, null, Map.of(TuneType.REEL, 60)));
        assertThat(proposal.change().lines()).containsExactly(
                new PiperChanges.Line("Usual session", "30 minutes", "45 minutes"),
                new PiperChanges.Line("Rest between items", "2 minutes", "1 minute"),
                new PiperChanges.Line("A date to be ready for", "None", "Made-up Contest, 6 March 2027"),
                new PiperChanges.Line("Usual length of a reel", "0:50", "1:00"));
        assertThat(proposal.change().action()).isEqualTo("Change 4 settings");
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson().extractingPath("$.usualMinutes").isEqualTo(30);

        assertThat(yes(proposal.id())).hasStatusOk();
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson().isLenientlyEqualTo("""
                {"usualMinutes": 45, "restSeconds": 60, "targetName": "Made-up Contest", "targetDate": "2027-03-06",
                 "usualLengths": {"REEL": 60}}""");
        assertThat(undo(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("Put your settings back as they were.");
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson().extractingPath("$.usualMinutes").isEqualTo(30);

        // Changed on the Settings screen since: Undo leaves them.
        var again = changes.proposeSettings(new PiperChanges.SettingsAsked(40, null, null, null, false, null, null, null));
        yes(again.id());
        send("PUT", "/settings", "{\"usualMinutes\": 50}");
        assertThat(undo(again.id())).bodyJson().extractingPath("$.text")
                .isEqualTo("You've changed your settings since, so I've left them as they are.");
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson().extractingPath("$.usualMinutes").isEqualTo(50);
    }

    @Test
    void settingsTheScreenWouldRefuseAreRefusedWhenProposed() {
        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposeSettings(
                new PiperChanges.SettingsAsked(null, 45, null, null, false, null, null, null))).withMessageContaining("half minutes");
        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposeSettings(
                new PiperChanges.SettingsAsked(null, null, LocalDate.of(2027, 3, 6), null, false, null, null, null)))
                .withMessageContaining("both a name and a date");
        assertThatIllegalArgumentException().isThrownBy(() -> changes.proposeSettings(
                new PiperChanges.SettingsAsked(30, null, null, null, false, null, null, null))).withMessageContaining("already");
        // A changed proposal can't be said yes to once the settings have moved on.
        var proposal = changes.proposeSettings(new PiperChanges.SettingsAsked(40, null, null, null, false, null, null, null));
        send("PUT", "/settings", "{\"usualMinutes\": 50}");
        assertThat(yes(proposal.id())).hasStatus(HttpStatus.CONFLICT);
    }

    private static io.github.connor2110.pipepractice.api.assistant.SetFormatChanges.SetEdit set(Long id, String name,
            boolean inRotation, Long... tuneIds) {
        return new io.github.connor2110.pipepractice.api.assistant.SetFormatChanges.SetEdit(id,
                new io.github.connor2110.pipepractice.api.fixedset.FixedSetService.FixedSetRequest(name, List.of(tuneIds),
                        inRotation), null);
    }

    @Test
    void setsAreMadeAndChangedOnAYesAndUndoPutsThemBackOrArchivesWhatItMade() {
        long reelA = tune("Made-up Reel A");
        long reelB = tune("Made-up Reel B");
        long medley = id(send("POST", "/fixed-sets", "{\"name\": \"Made-up Medley\", \"tuneIds\": [" + reelA + ", " + reelB + "]}"));

        var proposal = setsAndFormats.proposeSets(List.of(set(medley, "Made-up Medley", true, reelB, reelA),
                set(null, "Made-up Pair", false, reelA, reelB)));
        assertThat(proposal.kind()).isEqualTo("FIXED_SETS");
        assertThat(proposal.change().action()).isEqualTo("Save 2 sets");
        assertThat(proposal.change().lines()).containsExactly(
                new PiperChanges.Line("Made-up Medley", "Made-up Medley: Made-up Reel A, Made-up Reel B",
                        "Made-up Reel B, Made-up Reel A"),
                new PiperChanges.Line("Made-up Pair", "New", "Made-up Reel A, Made-up Reel B (paused)"));
        // The dry run saved nothing.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fixed_set", Integer.class)).isEqualTo(1);

        assertThat(yes(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Saved 2 sets.");
        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"name": "Made-up Medley", "tuneIds": [%d, %d]}, {"name": "Made-up Pair", "inRotation": false}]
                """.formatted(reelB, reelA));

        assertThat(undo(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("Took back 2 sets (any it made are in Archived).");
        assertThat(mvc.get().uri("/fixed-sets").exchange()).bodyJson().isLenientlyEqualTo("""
                [{"name": "Made-up Medley", "tuneIds": [%d, %d]}]""".formatted(reelA, reelB));
        assertThat(mvc.get().uri("/archive").exchange()).bodyJson().extractingPath("$.fixedSets[*].name").asArray()
                .containsExactly("Made-up Pair");
    }

    @Test
    void aSetTheScreenWouldRefuseIsRefusedWhenProposed() {
        long reelA = tune("Made-up Reel A");
        long reelB = tune("Made-up Reel B");
        mvc.post().uri("/archive/tunes/" + reelB).exchange();

        assertThatIllegalArgumentException().isThrownBy(() -> setsAndFormats.proposeSets(List.of(
                set(null, "Made-up Pair", true, reelA, reelB)))).withMessageContaining("Made-up Reel B is archived");
        assertThatIllegalArgumentException().isThrownBy(() -> setsAndFormats.proposeSets(List.of(
                set(null, " ", true, reelA)))).withMessageContaining("name");
        assertThatIllegalArgumentException().isThrownBy(() -> setsAndFormats.proposeSets(List.of(
                set(999L, "Made-up Pair", true, reelA)))).withMessageContaining("No fixed set with id 999");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM fixed_set", Integer.class)).isZero();
    }

    @Test
    void formatsAreMadeAndChangedOnAYesAndUndoPutsThemBack() {
        long own = id(send("POST", "/formats", "{\"name\": \"Air and jig\", \"slots\": [\"SLOW_AIR\", \"JIG_6_8\"]}"));
        var proposal = setsAndFormats.proposeFormats(List.of(
                new io.github.connor2110.pipepractice.api.assistant.SetFormatChanges.FormatEdit(own,
                        new io.github.connor2110.pipepractice.api.format.FormatService.FormatRequest("Air and jigs",
                                List.of(TuneType.SLOW_AIR, TuneType.JIG_6_8, TuneType.JIG_6_8)), null),
                new io.github.connor2110.pipepractice.api.assistant.SetFormatChanges.FormatEdit(null,
                        new io.github.connor2110.pipepractice.api.format.FormatService.FormatRequest("Two reels",
                                List.of(TuneType.REEL, TuneType.REEL)), null)));
        assertThat(proposal.change().lines()).containsExactly(
                new PiperChanges.Line("Air and jigs", "Air and jig: slow air, 6/8 jig", "slow air, 6/8 jig, 6/8 jig"),
                new PiperChanges.Line("Two reels", "New", "reel, reel"));

        assertThat(yes(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Saved 2 formats.");
        assertThat(mvc.get().uri("/formats").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .contains("Air and jigs", "Two reels");
        assertThat(undo(proposal.id())).hasStatusOk();
        assertThat(mvc.get().uri("/formats").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .contains("Air and jig").doesNotContain("Air and jigs", "Two reels");
        // A built-in format can't be changed.
        assertThatIllegalArgumentException().isThrownBy(() -> setsAndFormats.proposeFormats(List.of(
                new io.github.connor2110.pipepractice.api.assistant.SetFormatChanges.FormatEdit(own + 99,
                        new io.github.connor2110.pipepractice.api.format.FormatService.FormatRequest("MSR",
                                List.of(TuneType.REEL)), null)))).withMessageContaining("built-in ones can't be changed");
    }

    private static io.github.connor2110.pipepractice.api.session.SessionLog.PlayedItemBody played(long... tuneIds) {
        return new io.github.connor2110.pipepractice.api.session.SessionLog.PlayedItemBody(null,
                java.util.Arrays.stream(tuneIds).mapToObj(id ->
                        new io.github.connor2110.pipepractice.api.session.SessionLog.PlayedTuneBody(id, true)).toList());
    }

    @Test
    void aNightIsLoggedOnAYesAndUndoTakesItBackOut() {
        long reelA = tune("Made-up Reel A");
        long reelB = tune("Made-up Reel B");
        LocalDate today = LocalDate.of(2026, 12, 8);

        assertThatIllegalArgumentException().isThrownBy(() -> log.propose(null, LocalDate.of(2026, 12, 9),
                List.of(played(reelA)), today)).withMessageContaining("today or before");
        assertThatIllegalArgumentException().isThrownBy(() -> log.propose(null, LocalDate.of(2026, 12, 1),
                List.of(played(999)), today)).withMessageContaining("No tune with id 999");

        var proposal = log.propose(null, LocalDate.of(2026, 12, 1), List.of(played(reelA), played(reelB)), today);
        assertThat(proposal.kind()).isEqualTo("LOG");
        assertThat(proposal.change().title()).isEqualTo("To log, Tuesday 1 December 2026");
        assertThat(proposal.change().lines()).containsExactly(new PiperChanges.Line("Made-up Reel A", "", "Played"),
                new PiperChanges.Line("Made-up Reel B", "", "Played"));
        // Tried out, not saved.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM practice_session", Integer.class)).isZero();

        assertThat(yes(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Logged Tuesday 1 December 2026.");
        assertThat(log.night(LocalDate.of(2026, 12, 1))).singleElement().satisfies(night ->
                assertThat(night.items()).hasSize(2));
        assertThat(undo(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("Took Tuesday 1 December 2026 back out of your log.");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM practice_session", Integer.class)).isZero();
    }

    @Test
    void oneNightIsReadAndCorrectedOnAYesAndUndoPutsItBack() {
        long reelA = tune("Made-up Reel A");
        long reelB = tune("Made-up Reel B");
        send("POST", "/sessions", """
                {"date": "2026-12-01", "items": [{"tunes": [{"tuneId": %d, "played": true}]},
                  {"tunes": [{"tuneId": %d, "played": false}]}]}""".formatted(reelA, reelB));
        send("POST", "/sessions", """
                {"date": "2026-12-02", "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}""".formatted(reelB));

        // Only the night asked about.
        var night = log.night(LocalDate.of(2026, 12, 1));
        assertThat(night).singleElement().satisfies(one -> assertThat(one.items()).extracting(item ->
                item.tunes().getFirst().name() + " " + item.tunes().getFirst().played())
                .containsExactly("Made-up Reel A true", "Made-up Reel B false"));
        long session = night.getFirst().sessionId();

        var proposal = log.propose(session, null, List.of(played(reelA), played(reelB)), LocalDate.of(2026, 12, 8));
        assertThat(proposal.change().title()).isEqualTo("To change, Tuesday 1 December 2026");
        assertThat(proposal.change().lines()).containsExactly(new PiperChanges.Line("Made-up Reel B", "Not played", "Played"));
        assertThat(yes(proposal.id())).hasStatusOk();
        assertThat(log.night(LocalDate.of(2026, 12, 1)).getFirst().items().get(1).tunes().getFirst().played()).isTrue();

        assertThat(undo(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text")
                .isEqualTo("Put Tuesday 1 December 2026 back as it was.");
        assertThat(log.night(LocalDate.of(2026, 12, 1)).getFirst().items().get(1).tunes().getFirst().played()).isFalse();
        assertThatIllegalArgumentException().isThrownBy(() -> log.propose(session, null,
                List.of(played(reelA), new io.github.connor2110.pipepractice.api.session.SessionLog.PlayedItemBody(null,
                        List.of(new io.github.connor2110.pipepractice.api.session.SessionLog.PlayedTuneBody(reelB, false)))),
                LocalDate.of(2026, 12, 8))).withMessageContaining("like that already");
    }

    @Test
    void tonightIsProposedWithTheEnginesTunesOpensOnAYesAndHasNoUndo() {
        tune("Made-up Reel A");
        tune("Made-up Reel B");
        long plan = id(send("POST", "/session-plans", "{\"name\": \"Made-up Reels\", \"blocks\": [{\"kind\": \"TYPE\", "
                + "\"type\": \"REEL\", \"size\": 2}]}"));

        assertThatIllegalArgumentException().isThrownBy(() -> tonight.propose(2, null, LocalDate.of(2026, 12, 8)))
                .withMessageContaining("5 to 600 minutes");
        assertThatIllegalArgumentException().isThrownBy(() -> tonight.propose(null, plan + 99, LocalDate.of(2026, 12, 8)))
                .withMessageContaining("No plan with id");

        var proposal = tonight.propose(25, plan, LocalDate.of(2026, 12, 8));
        assertThat(proposal.kind()).isEqualTo("TONIGHT");
        assertThat(proposal.tonight()).isEqualTo(new io.github.connor2110.pipepractice.api.assistant.TonightChanges.TonightAsk(25, plan));
        assertThat(proposal.change().title()).startsWith("Tonight: Made-up Reels, 25 minutes (about ").endsWith(" with rests)");
        assertThat(proposal.change().action()).isEqualTo("Open in Tonight");
        // The engine's own choice, as the Tonight screen would get it.
        assertThat(proposal.change().lines()).singleElement().satisfies(line -> {
            assertThat(line.name()).isEqualTo("Reels");
            assertThat(line.after()).contains("Made-up Reel A").contains("Made-up Reel B");
        });

        assertThat(yes(proposal.id())).hasStatusOk().bodyJson().extractingPath("$.text").asString()
                .startsWith("Tonight's session is open in Tonight.");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM practice_session", Integer.class)).isZero();
        assertThat(undo(proposal.id())).hasStatus(HttpStatus.CONFLICT);
    }
}
