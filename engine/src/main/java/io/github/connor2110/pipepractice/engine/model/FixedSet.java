package io.github.connor2110.pipepractice.engine.model;

import java.util.List;

/**
 * A named, fixed list of tunes in a fixed order, such as a medley or a band MSR.
 *
 * <p>A fixed set counts as one thing. It is balanced only against other fixed sets, and playing it
 * never counts as a play of its tunes. It has its own rotation flag: pausing one of its tunes
 * doesn't affect it.
 *
 * @param id a unique id, used in the log and in session plans
 * @param name the set's name
 * @param tuneIds the ids of its tunes, in playing order
 * @param inRotation false while the set is paused
 */
public record FixedSet(String id, String name, List<String> tuneIds, boolean inRotation) {

    public FixedSet {
        Checks.requireText(id, "A fixed set needs an id");
        Checks.requireText(name, "Fixed set " + id + " needs a name");
        Checks.requireNotEmpty(tuneIds, "Fixed set " + id + " needs at least one tune");
        tuneIds = List.copyOf(tuneIds);
    }

    /** A fixed set in rotation. */
    public static FixedSet of(String id, String name, List<String> tuneIds) {
        return new FixedSet(id, name, tuneIds, true);
    }
}
