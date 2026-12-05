package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.time.LocalDate;
import java.util.TreeSet;

/**
 * How many nights in a row the piper has practised, worked out from the log alone.
 *
 * <p>A date counts if at least one tune was logged as played on it. Any missed date breaks a run,
 * a planned rest day included.
 *
 * @param current the run of consecutive dates ending today, or ending yesterday if nothing is
 *     logged yet today (so it doesn't drop to zero before tonight's session); otherwise 0
 * @param longest the longest run anywhere in the log, up to today
 */
public record Streaks(int current, int longest) {

    public static Streaks of(PracticeLog log, LocalDate today) {
        TreeSet<LocalDate> played = new TreeSet<>();
        for (LoggedSession session : log.sessions()) {
            if (!session.date().isAfter(today) && session.items().stream().anyMatch(Streaks::anyTunePlayed)) {
                played.add(session.date());
            }
        }

        int longest = 0;
        int run = 0;
        LocalDate previous = null;
        for (LocalDate date : played) {
            run = previous != null && previous.plusDays(1).equals(date) ? run + 1 : 1;
            longest = Math.max(longest, run);
            previous = date;
        }

        LocalDate end = played.contains(today) ? today : today.minusDays(1);
        int current = 0;
        while (played.contains(end.minusDays(current))) {
            current++;
        }
        return new Streaks(current, longest);
    }

    private static boolean anyTunePlayed(PlayedItem item) {
        return switch (item) {
            case PlayedItem.TunesPlayed tunes -> !tunes.playedTuneIds().isEmpty();
            case PlayedItem.FixedSetPlayed set -> !set.playedTuneIds().isEmpty();
        };
    }
}
