package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * What has been played, as of one date, worked out from the log. While a session is being filled,
 * tonight's picks are added too, so they count as played for the rest of the session.
 *
 * <p>Plays count towards balance only inside the 4-week window: the 28 days up to and including
 * the date. "Last played" looks back over the whole log. Pairings count inside the window, like
 * plays.
 *
 * <p>Mutable, and private to one recommendation: a fresh one is built from the log each time.
 */
final class PlayHistory {

    static final int BALANCE_WINDOW_DAYS = 28;

    private final LocalDate windowStart;
    private final Map<String, List<LocalDate>> tunePlays = new HashMap<>();
    private final Map<String, List<LocalDate>> fixedSetPlays = new HashMap<>();
    /** Keyed by the unordered pair of tune ids. */
    private final Map<Set<String>, Integer> pairings = new HashMap<>();

    private PlayHistory(LocalDate date) {
        this.windowStart = date.minusDays(BALANCE_WINDOW_DAYS - 1);
    }

    static PlayHistory of(PracticeLog log, LocalDate date) {
        PlayHistory history = new PlayHistory(date);
        for (LoggedSession session : log.sessions()) {
            for (PlayedItem item : session.items()) {
                history.add(session.date(), item);
            }
        }
        return history;
    }

    private void add(LocalDate day, PlayedItem item) {
        switch (item) {
            case PlayedItem.TunesPlayed tunes -> {
                List<String> played = tunes.playedTuneIds();
                played.forEach(id -> addTunePlay(day, id));
                addPairings(day, played);
            }
            case PlayedItem.FixedSetPlayed set -> {
                // Each tune played in it is a play of that tune (never a pairing); the set itself
                // only counts when played in full.
                set.playedTuneIds().forEach(id -> addTunePlay(day, id));
                if (set.complete()) {
                    addFixedSetPlay(day, set.fixedSetId());
                }
            }
        }
    }

    void addTunePlay(LocalDate day, String tuneId) {
        tunePlays.computeIfAbsent(tuneId, id -> new ArrayList<>()).add(day);
    }

    /** Every two different tunes played together on this day count as one pairing. */
    void addPairings(LocalDate day, List<String> tuneIdsPlayedTogether) {
        if (day.isBefore(windowStart)) {
            return;
        }
        List<String> distinct = tuneIdsPlayedTogether.stream().distinct().toList();
        for (int i = 0; i < distinct.size(); i++) {
            for (int j = i + 1; j < distinct.size(); j++) {
                pairings.merge(Set.of(distinct.get(i), distinct.get(j)), 1, Integer::sum);
            }
        }
    }

    void addFixedSetPlay(LocalDate day, String fixedSetId) {
        fixedSetPlays.computeIfAbsent(fixedSetId, id -> new ArrayList<>()).add(day);
    }

    /** Plays of this tune in the 4-week window. */
    int tunePlays(String tuneId) {
        return countSince(tunePlays, tuneId, windowStart);
    }

    Optional<LocalDate> tuneLastPlayed(String tuneId) {
        return last(tunePlays, tuneId);
    }

    boolean tunePlayedSince(String tuneId, LocalDate from) {
        return countSince(tunePlays, tuneId, from) > 0;
    }

    /** Complete plays of this fixed set in the 4-week window. */
    int fixedSetPlays(String fixedSetId) {
        return countSince(fixedSetPlays, fixedSetId, windowStart);
    }

    Optional<LocalDate> fixedSetLastPlayed(String fixedSetId) {
        return last(fixedSetPlays, fixedSetId);
    }

    boolean fixedSetPlayedSince(String fixedSetId, LocalDate from) {
        return countSince(fixedSetPlays, fixedSetId, from) > 0;
    }

    /** How often these two tunes were played together in the 4-week window. */
    int pairings(String tuneId, String otherTuneId) {
        if (tuneId.equals(otherTuneId)) {
            return 0;
        }
        return pairings.getOrDefault(Set.of(tuneId, otherTuneId), 0);
    }

    private static int countSince(Map<String, List<LocalDate>> plays, String id, LocalDate from) {
        return (int) plays.getOrDefault(id, List.of()).stream().filter(day -> !day.isBefore(from)).count();
    }

    private static Optional<LocalDate> last(Map<String, List<LocalDate>> plays, String id) {
        return plays.getOrDefault(id, List.of()).stream().max(LocalDate::compareTo);
    }
}
