package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;
import java.util.Objects;

/**
 * One tune in the piper's repertoire.
 *
 * @param id a unique id, used in the log
 * @param name the tune's name
 * @param type its type, which decides what it is balanced against
 * @param length how long it takes to play
 * @param notes free text; never null
 * @param inRotation false while the tune is paused; a paused tune is never recommended
 * @param focus a focus tune, being polished: it comes up about twice as often as the rest of its
 *     type (PLAN.md, "Focus tunes"; Connor, 5 Dec 2026)
 * @param key its key, if the piper has said; null otherwise. Among tunes equally behind and equally
 *     paired, an item prefers one in a key its tunes of the same type haven't got (PLAN.md, "Tune keys")
 */
public record Tune(String id, String name, TuneType type, Duration length, String notes, boolean inRotation,
        boolean focus, TuneKey key) {

    /** How many times as often a focus tune comes up as the rest of its type. */
    public static final int FOCUS_SHARE = 2;

    public Tune {
        Checks.requireText(id, "A tune needs an id");
        Checks.requireText(name, "Tune " + id + " needs a name");
        Objects.requireNonNull(type, "Tune " + id + " needs a type");
        Checks.requirePositive(length, "Tune " + id + " needs a length above zero");
        notes = Objects.requireNonNullElse(notes, "");
    }

    /** A tune with no key. */
    public Tune(String id, String name, TuneType type, Duration length, String notes, boolean inRotation,
            boolean focus) {
        this(id, name, type, length, notes, inRotation, focus, null);
    }

    /** A tune that isn't a focus tune, with no key. */
    public Tune(String id, String name, TuneType type, Duration length, String notes, boolean inRotation) {
        this(id, name, type, length, notes, inRotation, false, null);
    }

    /** A tune in rotation with no notes. */
    public static Tune of(String id, String name, TuneType type, Duration length) {
        return new Tune(id, name, type, length, "", true);
    }

    /** This tune, paused. */
    public Tune paused() {
        return new Tune(id, name, type, length, notes, false, focus, key);
    }

    /** This tune, as a focus tune. */
    public Tune focused() {
        return new Tune(id, name, type, length, notes, inRotation, true, key);
    }

    /** This tune, in a key. */
    public Tune inKey(TuneKey newKey) {
        return new Tune(id, name, type, length, notes, inRotation, focus, newKey);
    }

    /**
     * Its plays weighed for balance, in halves of a play: a focus tune's count once and others'
     * twice, so a focus tune balances at {@link #FOCUS_SHARE} times the plays of the rest.
     */
    public int weighedPlays(int plays) {
        return focus ? plays : plays * FOCUS_SHARE;
    }
}
