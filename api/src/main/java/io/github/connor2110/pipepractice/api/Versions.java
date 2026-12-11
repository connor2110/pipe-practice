package io.github.connor2110.pipepractice.api;

/**
 * Two devices editing the same thing (builder note 50, point 3): each tune, fixed set, format, plan
 * and the settings has a version, sent to the app with it and sent back on a change in an
 * If-Match header. A change made from an older version is refused, and nothing is saved.
 */
public final class Versions {

    /** Connor's wording (11 Dec 2026: "those words are fine"). */
    public static final String CHANGED = "This was changed on another device. Reload to see the latest.";

    private Versions() {
    }

    /**
     * The version an If-Match header names, or null with none (an app from before versions, or
     * the assistant's own changes): then nothing is checked. Quotes and a weak "W/" are allowed.
     */
    public static Long fromIfMatch(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String value = header.strip().replaceFirst("^W/", "").replace("\"", "");
        if (!value.matches("[0-9]{1,18}")) {
            throw new IllegalArgumentException("If-Match is a version number, as the app was given it");
        }
        return Long.valueOf(value);
    }

    /** Refuses a change made from another version than the one stored: a 409, nothing saved. */
    public static void check(Long expected, long stored) {
        if (expected != null && expected != stored) {
            throw new ConflictException(CHANGED);
        }
    }
}
