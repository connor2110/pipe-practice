package io.github.connor2110.pipepractice.engine.model;

import java.util.List;

/**
 * A fixed shape of tune types played together, such as an MSR: one 2/4 march, one strathspey and
 * one reel, in that order. The engine fills each slot with a tune of the slot's type.
 *
 * @param id a unique id, used by session plans
 * @param name the name a piper would use
 * @param slots the tune type of each slot, in playing order
 */
public record Format(String id, String name, List<TuneType> slots) {

    /** March, strathspey and reel. The march in an MSR is always a 2/4 march. */
    public static final Format MSR = new Format("msr", "MSR",
            List.of(TuneType.MARCH_2_4, TuneType.STRATHSPEY, TuneType.REEL));

    public static final Format HORNPIPE_AND_JIG = new Format("hornpipe-and-jig", "Hornpipe & Jig",
            List.of(TuneType.HORNPIPE, TuneType.JIG_6_8)); // A 6/8 jig only (Connor, 8 Dec 2026).

    /** The formats every piper has without adding them. */
    public static final List<Format> BUILT_IN = List.of(MSR, HORNPIPE_AND_JIG);

    public Format {
        Checks.requireText(id, "A format needs an id");
        Checks.requireText(name, "Format " + id + " needs a name");
        Checks.requireNotEmpty(slots, "Format " + id + " needs at least one slot");
        slots = List.copyOf(slots);
    }
}
