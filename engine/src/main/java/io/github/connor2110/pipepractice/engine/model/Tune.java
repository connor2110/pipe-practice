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
 */
public record Tune(String id, String name, TuneType type, Duration length, String notes, boolean inRotation,
        boolean focus) {

    /** How many times as often a focus tune comes up as the rest of its type. */
    public static final int FOCUS_SHARE = 2;

    public Tune {
        Checks.requireText(id, "A tune needs an id");
        Checks.requireText(name, "Tune " + id + " needs a name");
        Objects.requireNonNull(type, "Tune " + id + " needs a type");
        Checks.requirePositive(length, "Tune " + id + " needs a length above zero");
        notes = Objects.requireNonNullElse(notes, "");
    }

    /** A tune that isn't a focus tune. */
    public Tune(String id, String name, TuneType type, Duration length, String notes, boolean inRotation) {
        this(id, name, type, length, notes, inRotation, false);
    }

    /** A tune in rotation with no notes. */
    public static Tune of(String id, String name, TuneType type, Duration length) {
        return new Tune(id, name, type, length, "", true);
    }

    /** This tune, paused. */
    public Tune paused() {
        return new Tune(id, name, type, length, notes, false, focus);
    }

    /** This tune, as a focus tune. */
    public Tune focused() {
        return new Tune(id, name, type, length, notes, inRotation, true);
    }

    /**
     * Its plays weighed for balance, in halves of a play: a focus tune's count once and others'
     * twice, so a focus tune balances at {@link #FOCUS_SHARE} times the plays of the rest.
     */
    public int weighedPlays(int plays) {
        return focus ? plays : plays * FOCUS_SHARE;
    }
}
