package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

/** Streaks, checked against a plain day-by-day count over random logs. */
class StreaksProperties {

    private static final int DAYS = 60;

    /** A log with a tune played on each of these days before today (0 is today). */
    private static PracticeLog log(Set<Integer> daysAgo) {
        List<LoggedSession> sessions = new ArrayList<>();
        for (int days = DAYS; days >= 0; days--) {
            if (daysAgo.contains(days)) {
                sessions.add(session(TODAY.minusDays(days), null, played("reel-1")));
            }
        }
        return new PracticeLog(sessions);
    }

    @Property
    void matchesADayByDayCount(@ForAll @Size(max = 40) Set<@IntRange(min = 0, max = DAYS) Integer> daysAgo) {
        Streaks streaks = Streaks.of(log(daysAgo), TODAY);

        // Walk the days oldest first, counting runs.
        int longest = 0;
        int run = 0;
        for (int days = DAYS; days >= 0; days--) {
            run = daysAgo.contains(days) ? run + 1 : 0;
            longest = Math.max(longest, run);
        }
        int current = 0;
        int from = daysAgo.contains(0) ? 0 : 1;
        while (daysAgo.contains(from + current)) {
            current++;
        }
        assertThat(streaks).isEqualTo(new Streaks(current, longest));
    }

    @Property
    void theCurrentStreakIsNeverLongerThanTheLongestRun(
            @ForAll @Size(max = 40) Set<@IntRange(min = 0, max = DAYS) Integer> daysAgo) {
        Streaks streaks = Streaks.of(log(daysAgo), TODAY);

        assertThat(streaks.current()).isLessThanOrEqualTo(streaks.longest());
    }

    @Property
    void anotherTuneOnANightAlreadyPlayedChangesNothing(
            @ForAll @Size(min = 1, max = 40) Set<@IntRange(min = 0, max = DAYS) Integer> daysAgo) {
        PracticeLog log = log(daysAgo);
        LoggedSession last = log.sessions().getLast();

        PracticeLog more = log.append(session(last.date(), null, played("reel-2")));

        assertThat(Streaks.of(more, TODAY)).isEqualTo(Streaks.of(log, TODAY));
    }
}
