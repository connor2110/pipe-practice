package io.github.connor2110.pipepractice.engine.model;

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

    /** One particular fixed set. */
    record NamedFixedSet(String fixedSetId) implements ItemKind {
        public NamedFixedSet {
            Checks.requireText(fixedSetId, "A fixed set block needs a fixed set id");
        }
    }
}
