package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.group;
import static io.github.connor2110.pipepractice.engine.Fixtures.ids;
import static io.github.connor2110.pipepractice.engine.Fixtures.log;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.repertoire;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static io.github.connor2110.pipepractice.engine.model.TuneType.REEL;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Several dates to be ready for (builder note 54; Connor, 11 Dec 2026): the one in charge is the
 * nearest still to come, and the 14-day rule is the same for it as for a single date. Close
 * together, the next date's fortnight has already begun, so nothing is asked for twice.
 */
class SeveralDatesTest {

    private final Recommender recommender = new Recommender();
    private final Repertoire reels = repertoire(tunes(REEL, 3));
    private final List<SessionPlan> plans = List.of(plan("A", 1, group(REEL, 1, 1)));

    private static Settings dates(LocalDate... dates) {
        return new Settings(Duration.ofMinutes(30), List.of(dates), Duration.ZERO);
    }

    private Recommendation tonight(Settings settings, PracticeLog log, LocalDate night) {
        return recommender.recommend(RecommendationRequest.usual(reels, plans, settings, log, night));
    }

    @Test
    void theDateInChargeIsTheNearestStillToComeAndPastOnesAreIgnored() {
        Settings settings = dates(TODAY.minusDays(3), TODAY.plusDays(20), TODAY.plusDays(5));

        assertThat(settings.dates()).containsExactly(TODAY.minusDays(3), TODAY.plusDays(5), TODAY.plusDays(20));
        assertThat(settings.inCharge(TODAY)).contains(TODAY.plusDays(5));
        assertThat(settings.inCharge(TODAY.plusDays(6))).contains(TODAY.plusDays(20));
        assertThat(settings.inCharge(TODAY.plusDays(21))).isEmpty();
        // Tonight works towards the one in charge, as for one date.
        assertThat(tonight(settings, PracticeLog.EMPTY, TODAY).dateReport().orElseThrow().targetDate())
                .isEqualTo(TODAY.plusDays(5));
    }

    @Test
    void aDateTodayIsInCharge() {
        assertThat(tonight(dates(TODAY, TODAY.plusDays(9)), PracticeLog.EMPTY, TODAY).dateReport().orElseThrow().daysLeft())
                .isZero();
    }

    @Test
    void twoOnTheSameDayAreOne() {
        Settings settings = dates(TODAY.plusDays(5), TODAY.plusDays(5));

        assertThat(settings.dates()).containsExactly(TODAY.plusDays(5));
        assertThat(tonight(settings, PracticeLog.EMPTY, TODAY))
                .isEqualTo(tonight(dates(TODAY.plusDays(5)), PracticeLog.EMPTY, TODAY));
    }

    @Test
    void twoFarApartAreEachTheirOwnFortnightAndTheLaterIsntNamed() {
        Settings settings = dates(TODAY.plusDays(5), TODAY.plusDays(40));

        DateReport report = tonight(settings, PracticeLog.EMPTY, TODAY).dateReport().orElseThrow();
        assertThat(report.targetDate()).isEqualTo(TODAY.plusDays(5));
        assertThat(report.nextDate()).isEmpty();
        // Between them, outside the later one's fortnight: nothing to report.
        assertThat(tonight(settings, PracticeLog.EMPTY, TODAY.plusDays(10)).dateReport()).isEmpty();
    }

    @Test
    void theDayAfterACompetitionWithAnotherAWeekLaterOnlyWhatHasntBeenPlayedSinceItsFortnightBeganIsNeeded() {
        // A competition today, another a week later. reel-1 was played 8 days ago (before the
        // second's fortnight began, 6 days ago) and reel-2 3 days ago (inside it); reel-3 never.
        LocalDate first = TODAY;
        LocalDate second = TODAY.plusDays(7);
        PracticeLog log = log(
                session(TODAY.minusDays(8), null, played("reel-1")),
                session(TODAY.minusDays(3), null, played("reel-2")));
        LocalDate dayAfter = first.plusDays(1);

        DateReport report = tonight(dates(first, second), log, dayAfter).dateReport().orElseThrow();
        assertThat(report.targetDate()).isEqualTo(second);
        // Tonight plays one reel; still to play after it is whichever of reel-1 and reel-3 it
        // didn't: reel-2's play 3 days ago counts for the second date too.
        assertThat(report.tunesStillToPlay()).extracting(Tune::id).doesNotContain("reel-2").hasSize(1);
    }

    @Test
    void anotherDateInsideTheSameFortnightIsNamedForTonightsLine() {
        Settings settings = dates(TODAY.plusDays(5), TODAY.plusDays(8), TODAY.plusDays(30));

        DateReport report = tonight(settings, PracticeLog.EMPTY, TODAY).dateReport().orElseThrow();
        assertThat(report.targetDate()).isEqualTo(TODAY.plusDays(5));
        assertThat(report.nextDate()).contains(TODAY.plusDays(8));
    }

    @Test
    void oneDateInAListIsTheSameAsTheSingleDateItWas() {
        Settings asList = dates(TODAY.plusDays(5));
        Settings asBefore = new Settings(Duration.ofMinutes(30), Optional.of(TODAY.plusDays(5)));

        assertThat(asList).isEqualTo(asBefore);
        assertThat(asList.targetDate()).contains(TODAY.plusDays(5));
        assertThat(ids(tonight(asList, PracticeLog.EMPTY, TODAY).session()))
                .isEqualTo(ids(tonight(asBefore, PracticeLog.EMPTY, TODAY).session()));
    }
}
