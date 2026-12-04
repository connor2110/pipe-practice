package io.github.connor2110.pipepractice.engine.log;

import io.github.connor2110.pipepractice.engine.model.Checks;
import java.util.List;

/** One item the piper logged as played (or partly played) in a session. */
public sealed interface PlayedItem {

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
        public List<String> playedTuneIds() {
            return tunes.stream().filter(PlayedTune::played).map(PlayedTune::tuneId).toList();
        }
    }

    /**
     * A fixed set. It counts as one play of the set only if played in full; a partly played set
     * isn't a play and comes round again. It never counts as a play of its tunes.
     */
    record FixedSetPlayed(String fixedSetId, boolean complete) implements PlayedItem {
        public FixedSetPlayed {
            Checks.requireText(fixedSetId, "A played fixed set needs a fixed set id");
        }
    }
}
