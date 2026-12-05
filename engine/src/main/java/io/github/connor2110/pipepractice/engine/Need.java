package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.time.LocalDate;

/**
 * How much tunes need a play, from the log as of a date (tonight's picks not included).
 *
 * <p>A tune is short of the top of its type by (the most plays in the last 4 weeks of any tune of
 * its type in rotation) minus (its own plays). A focus tune's share is {@link Tune#FOCUS_SHARE}
 * times the rest's, so plays are weighed ({@link Tune#weighedPlays}) to find the top, and the
 * shortfall is in the tune's own plays. The app tags it "Behind" from
 * {@link Progress#BEHIND_TAG_PLAYS} plays short; the drop and add order count every play.
 * A fixed set is measured the same way against the other sets in rotation.
 */
final class Need {

    private final Repertoire repertoire;
    private final PlayHistory history;

    Need(Repertoire repertoire, PracticeLog log, LocalDate date) {
        this.repertoire = repertoire;
        this.history = PlayHistory.of(log, date);
    }

    /** An item's need: the total its tunes are short of the top (a fixed set: the set's own). */
    int of(PracticeItem item) {
        if (item instanceof PracticeItem.FixedSetItem set) {
            return shortOfTop(set.fixedSet());
        }
        return item.tunes().stream().mapToInt(this::shortOfTop).sum();
    }

    int shortOfTop(Tune tune) {
        int top = repertoire.inRotation(tune.type()).stream()
                .mapToInt(other -> other.weighedPlays(history.tunePlays(other.id())))
                .max().orElse(0);
        int short_ = top - tune.weighedPlays(history.tunePlays(tune.id()));
        // In the tune's own plays: each play of a focus tune is one weighed unit, of another two.
        // Half a play short counts as one, so the drop and add order see every shortfall.
        return Math.max(0, tune.focus() ? short_ : Math.ceilDiv(short_, Tune.FOCUS_SHARE));
    }

    int shortOfTop(FixedSet set) {
        int top = repertoire.fixedSets().stream()
                .filter(FixedSet::inRotation)
                .mapToInt(other -> history.fixedSetPlays(other.id()))
                .max().orElse(0);
        return Math.max(0, top - history.fixedSetPlays(set.id()));
    }
}
