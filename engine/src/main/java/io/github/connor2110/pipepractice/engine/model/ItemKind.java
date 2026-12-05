package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;

/**
 * What one item in a session plan's block is. The plan says which kinds to play; the engine picks
 * the tunes or set that fill each one.
 */
public sealed interface ItemKind {

    /** A combination for a format, such as an MSR: one tune per slot. */
    record OfFormat(String formatId) implements ItemKind {
        public OfFormat {
            Checks.requireText(formatId, "A format block needs a format id");
        }
    }

    /**
     * A number of tunes of one type: the piper's own group (three 3/4 marches) or, with a size of
     * one, a single tune (a piobaireachd).
     */
    record OfType(TuneType type, int size) implements ItemKind {
        public OfType {
            if (type == null || size < 1) {
                throw new IllegalArgumentException("A group needs a tune type and at least one tune");
            }
        }
    }

    /** Whichever fixed set in rotation is most behind. */
    record AnyFixedSet() implements ItemKind {
    }

    /**
     * A timed block, such as a warm-up or technique (with Advanced on; Connor, 5 Dec 2026): the
     * piper's own name for it and how long. It counts towards the session's time but isn't
     * logged or balanced.
     */
    record Timed(String label, Duration length) implements ItemKind {

        /** The longest name a timed block takes. */
        public static final int MAX_LABEL = 40;
        /** The longest a timed block can be. */
        public static final Duration MAX_LENGTH = Duration.ofMinutes(60);

        public Timed {
            Checks.requireText(label, "A timed block needs a name, such as Warm-up");
            label = label.strip();
            if (label.length() > MAX_LABEL) {
                throw new IllegalArgumentException("A timed block's name is at most " + MAX_LABEL + " characters");
            }
            Checks.requirePositive(length, "A timed block needs a length above zero");
            if (length.compareTo(MAX_LENGTH) > 0) {
                throw new IllegalArgumentException("A timed block is at most an hour");
            }
        }
    }

    /** One particular fixed set. */
    record NamedFixedSet(String fixedSetId) implements ItemKind {
        public NamedFixedSet {
            Checks.requireText(fixedSetId, "A fixed set block needs a fixed set id");
        }
    }
}
