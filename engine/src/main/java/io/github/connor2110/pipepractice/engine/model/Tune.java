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
 */
public record Tune(String id, String name, TuneType type, Duration length, String notes, boolean inRotation) {

    public Tune {
        Checks.requireText(id, "A tune needs an id");
        Checks.requireText(name, "Tune " + id + " needs a name");
        Objects.requireNonNull(type, "Tune " + id + " needs a type");
        Checks.requirePositive(length, "Tune " + id + " needs a length above zero");
        notes = Objects.requireNonNullElse(notes, "");
    }

    /** A tune in rotation with no notes. */
    public static Tune of(String id, String name, TuneType type, Duration length) {
        return new Tune(id, name, type, length, "", true);
    }

    /** This tune, paused. */
    public Tune paused() {
        return new Tune(id, name, type, length, notes, false);
    }
}
