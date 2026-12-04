package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.time.LocalDate;
import java.util.List;

/**
 * Counts worked out straight from a log, written separately from {@link PlayHistory} so the
 * property tests don't check the engine against itself.
 */
final class LogCounts {

    private LogCounts() {
    }

    /** Plays of a tune in the 28 days up to and including {@code date}. */
    static int plays(PracticeLog log, String tuneId, LocalDate date) {
        int plays = 0;
        for (LoggedSession session : log.sessions()) {
            if (inWindow(session.date(), date)) {
                for (List<String> played : tunesPlayedTogether(session)) {
                    plays += (int) played.stream().filter(tuneId::equals).count();
                }
            }
        }
        return plays;
    }

    /** Items in the 28-day window in which both tunes were played. */
    static int pairings(PracticeLog log, String tuneId, String otherTuneId, LocalDate date) {
        if (tuneId.equals(otherTuneId)) {
            return 0;
        }
        int pairings = 0;
        for (LoggedSession session : log.sessions()) {
            if (inWindow(session.date(), date)) {
                for (List<String> played : tunesPlayedTogether(session)) {
                    if (played.contains(tuneId) && played.contains(otherTuneId)) {
                        pairings++;
                    }
                }
            }
        }
        return pairings;
    }

    static boolean tunePlayedSince(PracticeLog log, String tuneId, LocalDate from) {
        return log.sessions().stream()
                .filter(session -> !session.date().isBefore(from))
                .anyMatch(session -> tunesPlayedTogether(session).stream().anyMatch(ids -> ids.contains(tuneId)));
    }

    static boolean fixedSetPlayedInFullSince(PracticeLog log, String fixedSetId, LocalDate from) {
        return log.sessions().stream()
                .filter(session -> !session.date().isBefore(from))
                .flatMap(session -> session.items().stream())
                .anyMatch(item -> item instanceof PlayedItem.FixedSetPlayed(String id, boolean complete)
                        && complete && id.equals(fixedSetId));
    }

    private static boolean inWindow(LocalDate day, LocalDate date) {
        return !day.isAfter(date) && day.isAfter(date.minusDays(28));
    }

    private static List<List<String>> tunesPlayedTogether(LoggedSession session) {
        return session.items().stream()
                .filter(item -> item instanceof PlayedItem.TunesPlayed)
                .map(item -> ((PlayedItem.TunesPlayed) item).playedTuneIds())
                .toList();
    }
}
