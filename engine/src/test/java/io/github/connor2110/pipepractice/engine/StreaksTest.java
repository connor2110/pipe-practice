package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.set;
import static io.github.connor2110.pipepractice.engine.Fixtures.skipped;
import static io.github.connor2110.pipepractice.engine.Fixtures.tune;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class StreaksTest {

    /** A log with a tune played on each of these days before today (0 is today). */
    private static PracticeLog playedDaysAgo(int... daysAgo) {
        return new PracticeLog(Arrays.stream(daysAgo).boxed().sorted((a, b) -> b - a)
                .map(days -> session(TODAY.minusDays(days), null, played("reel-1")))
                .toList());
    }

    @Test
    void anEmptyLogHasNoStreak() {
        assertThat(Streaks.of(PracticeLog.EMPTY, TODAY)).isEqualTo(new Streaks(0, 0));
    }

    @Test
    void theStreakEndsToday() {
        assertThat(Streaks.of(playedDaysAgo(0, 1, 2), TODAY)).isEqualTo(new Streaks(3, 3));
    }

    @Test
    void beforeTonightsSessionItStillCountsUpToYesterday() {
        assertThat(Streaks.of(playedDaysAgo(1, 2, 3), TODAY)).isEqualTo(new Streaks(3, 3));
    }

    @Test
    void aMissedDayEndsIt() {
        // Rest day the day before yesterday; a longer run before that.
        assertThat(Streaks.of(playedDaysAgo(0, 1, 3, 4, 5, 6), TODAY)).isEqualTo(new Streaks(2, 4));
        // Nothing yesterday or today: no current streak.
        assertThat(Streaks.of(playedDaysAgo(2, 3), TODAY)).isEqualTo(new Streaks(0, 2));
    }

    @Test
    void aDateCountsOnlyIfATuneWasPlayed() {
        PlayedItem nothingPlayed = new PlayedItem.TunesPlayed(List.of(new PlayedTune("reel-1", false)));
        PracticeLog log = new PracticeLog(List.of(
                session(TODAY.minusDays(2), null, played("reel-1")),
                session(TODAY.minusDays(1), null, nothingPlayed),
                new LoggedSession(TODAY, java.util.Optional.empty(), List.of())));

        assertThat(Streaks.of(log, TODAY)).isEqualTo(new Streaks(0, 1));
    }

    @Test
    void aTunePlayedInAFixedSetCounts() {
        PracticeLog log = new PracticeLog(List.of(
                session(TODAY.minusDays(1), null, set("medley", tune("reel-1"), skipped("jig-1"))),
                session(TODAY, null, played("reel-1"))));

        assertThat(Streaks.of(log, TODAY)).isEqualTo(new Streaks(2, 2));
    }

    @Test
    void twoSessionsOnOneDateAreOneNight() {
        PracticeLog log = new PracticeLog(List.of(
                session(TODAY, "A", played("reel-1")),
                session(TODAY, "B", played("reel-2"))));

        assertThat(Streaks.of(log, TODAY)).isEqualTo(new Streaks(1, 1));
    }
}
