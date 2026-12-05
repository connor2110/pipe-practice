package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.util.List;
import java.util.function.Predicate;

/** One item of a recommended session, with its tunes chosen. Items are never shortened. */
public sealed interface PracticeItem {

    /** The tunes, in playing order. */
    List<Tune> tunes();

    /** How long the item takes: the total of its tunes. */
    default Duration length() {
        return tunes().stream().map(Tune::length).reduce(Duration.ZERO, Duration::plus);
    }

    /**
     * What kind of item this is, for a replacement or another like it. A fixed set's kind is "any
     * fixed set", so its replacement is another set.
     */
    ItemKind kind();

    /** The item as a log entry, with each tune marked played if {@code played} says so. */
    PlayedItem asPlayed(Predicate<Tune> played);

    /** The item as a log entry, played in full. */
    default PlayedItem asPlayed() {
        return asPlayed(tune -> true);
    }

    /** A combination for a format, such as an MSR: one tune per slot, in slot order. */
    record Combination(Format format, List<Tune> tunes) implements PracticeItem {
        public Combination {
            tunes = List.copyOf(tunes);
        }

        @Override
        public ItemKind kind() {
            return new ItemKind.OfFormat(format.id());
        }

        @Override
        public PlayedItem asPlayed(Predicate<Tune> played) {
            return playedTunes(tunes, played);
        }
    }

    /** Tunes of one type: the piper's own group, or a single tune when there is one. */
    record Group(TuneType type, List<Tune> tunes) implements PracticeItem {
        public Group {
            tunes = List.copyOf(tunes);
        }

        @Override
        public ItemKind kind() {
            return new ItemKind.OfType(type, tunes.size());
        }

        @Override
        public PlayedItem asPlayed(Predicate<Tune> played) {
            return playedTunes(tunes, played);
        }
    }

    /**
     * A fixed set, with its tunes. It is a play of the set only if played in full; each tune
     * played in it is a play of that tune.
     */
    record FixedSetItem(FixedSet fixedSet, List<Tune> tunes) implements PracticeItem {
        public FixedSetItem {
            tunes = List.copyOf(tunes);
        }

        @Override
        public ItemKind kind() {
            return new ItemKind.AnyFixedSet();
        }

        @Override
        public PlayedItem asPlayed(Predicate<Tune> played) {
            return new PlayedItem.FixedSetPlayed(fixedSet.id(), playedTunes(tunes, played).tunes());
        }
    }

    /**
     * A timed block, such as a warm-up: no tunes, just its time, which counts towards the session.
     * It isn't logged (PLAN.md section 9): the app leaves it out of what it writes to the log.
     */
    record Timed(String label, Duration length) implements PracticeItem {
        public Timed {
            new ItemKind.Timed(label, length); // The same checks as the plan's block.
            label = label.strip();
        }

        @Override
        public List<Tune> tunes() {
            return List.of();
        }

        @Override
        public ItemKind kind() {
            return new ItemKind.Timed(label, length);
        }

        /** Never: a timed block isn't logged. */
        @Override
        public PlayedItem asPlayed(Predicate<Tune> played) {
            throw new IllegalStateException("A timed block (" + label + ") isn't logged");
        }
    }

    private static PlayedItem.TunesPlayed playedTunes(List<Tune> tunes, Predicate<Tune> played) {
        return new PlayedItem.TunesPlayed(
                tunes.stream().map(tune -> new PlayedTune(tune.id(), played.test(tune))).toList());
    }
}
