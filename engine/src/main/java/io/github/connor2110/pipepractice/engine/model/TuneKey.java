package io.github.connor2110.pipepractice.engine.model;

/**
 * A tune's key, as pipers name it (Connor, 5 Dec 2026). The four that cover nearly all light
 * music, from Tim Cummings' survey of over 1,000 tunes ("Theory Top-Up", Piping Today): A (A
 * Mixolydian, A Major, gapped and pentatonic A, about 63%), D (D Major, about 28%), B minor (5-6%)
 * and G (about 1%). A tune in another key, or one that changes key, is left without one.
 */
public enum TuneKey {
    A("A"),
    D("D"),
    B_MINOR("B minor"),
    G("G");

    private final String displayName;

    TuneKey(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
