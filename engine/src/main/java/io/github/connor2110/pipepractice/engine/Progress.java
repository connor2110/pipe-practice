package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Where each tune and fixed set stands, as of a date: what the app's Repertoire and Progress
 * screens show. Worked out from the log alone.
 *
 * @param tunes every tune, in repertoire order
 * @param fixedSets every fixed set, in repertoire order
 * @param streaks nights in a row with a tune played
 */
public record Progress(List<TuneProgress> tunes, List<FixedSetProgress> fixedSets, Streaks streaks) {

    public Progress {
        tunes = List.copyOf(tunes);
        fixedSets = List.copyOf(fixedSets);
    }

    /**
     * @param plays plays in the last 4 weeks, a fixed set's included
     * @param lastPlayed looking back over the whole log
     * @param behind in rotation, and at least one play short of the most-played tune of its type
     */
    public record TuneProgress(Tune tune, int plays, Optional<LocalDate> lastPlayed, boolean behind) {
    }

    /**
     * @param plays plays in full in the last 4 weeks
     * @param behind in rotation, and at least one play short of the most-played set
     */
    public record FixedSetProgress(FixedSet fixedSet, int plays, Optional<LocalDate> lastPlayed, boolean behind) {
    }

    public static Progress of(Repertoire repertoire, PracticeLog log, LocalDate date) {
        PlayHistory history = PlayHistory.of(log, date);
        Need need = new Need(repertoire, log, date);
        List<TuneProgress> tunes = repertoire.tunes().stream()
                .map(tune -> new TuneProgress(tune, history.tunePlays(tune.id()), history.tuneLastPlayed(tune.id()),
                        tune.inRotation() && need.shortOfTop(tune) >= 1))
                .toList();
        List<FixedSetProgress> sets = repertoire.fixedSets().stream()
                .map(set -> new FixedSetProgress(set, history.fixedSetPlays(set.id()),
                        history.fixedSetLastPlayed(set.id()), set.inRotation() && need.shortOfTop(set) >= 1))
                .toList();
        return new Progress(tunes, sets, Streaks.of(log, date));
    }
}
