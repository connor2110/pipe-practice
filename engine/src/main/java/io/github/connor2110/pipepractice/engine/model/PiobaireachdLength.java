package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;

/** A piobaireachd is entered as short, medium or long rather than with an exact length. */
public enum PiobaireachdLength {
    SHORT(Duration.ofMinutes(7)),
    MEDIUM(Duration.ofMinutes(12)),
    LONG(Duration.ofMinutes(20));

    private final Duration length;

    PiobaireachdLength(Duration length) {
        this.length = length;
    }

    public Duration length() {
        return length;
    }
}
