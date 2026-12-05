package io.github.connor2110.pipepractice.engine.log;

import io.github.connor2110.pipepractice.engine.model.Checks;
import java.util.List;

/** One item the piper logged as played (or partly played) in a session. */
public sealed interface PlayedItem {

    /** The ids of the tunes actually played, in order. */
    List<String> playedTuneIds();

    /**
     * Tunes played together: a combination such as an MSR, the piper's own group, or a single tune.
     * Each tune played counts as one play of it, and the tunes played count as paired with each
     * other.
     */
    record TunesPlayed(List<PlayedTune> tunes) implements PlayedItem {
        public TunesPlayed {
            Checks.requireNotEmpty(tunes, "A played item needs at least one tune");
            tunes = List.copyOf(tunes);
        }

        /** The ids of the tunes actually played, in order. */
        @Override
        public List<String> playedTuneIds() {
            return tunes.stream().filter(PlayedTune::played).map(PlayedTune::tuneId).toList();
        }
    }

    /**
     * A fixed set, with each of its tunes marked played or not. It counts as a play of the set
     * only if played in full; a partly played set isn't a play of the set and comes round again.
     * Every tune played in it counts as a play of that tune, but tunes in a set are never counted
     * as paired with each other.
     */
    record FixedSetPlayed(String fixedSetId, List<PlayedTune> tunes) implements PlayedItem {
        public FixedSetPlayed {
            Checks.requireText(fixedSetId, "A played fixed set needs a fixed set id");
            Checks.requireNotEmpty(tunes, "Played fixed set " + fixedSetId + " needs its tunes");
            tunes = List.copyOf(tunes);
        }

        /** Played in full: every tune in it was played. */
        public boolean complete() {
            return tunes.stream().allMatch(PlayedTune::played);
        }

        /** The ids of the tunes actually played, in order. */
        @Override
        public List<String> playedTuneIds() {
            return tunes.stream().filter(PlayedTune::played).map(PlayedTune::tuneId).toList();
        }
    }
}
