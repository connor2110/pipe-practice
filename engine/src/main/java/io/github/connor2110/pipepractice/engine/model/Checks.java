package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Argument checks shared by the model's records. Each throws IllegalArgumentException. */
public final class Checks {

    private Checks() {
    }

    public static void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }

    public static void requirePositive(Duration value, String message) {
        if (value == null || value.isNegative() || value.isZero()) {
            throw new IllegalArgumentException(message);
        }
    }

    public static void requireNotEmpty(Collection<?> values, String message) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
    }

    /** Fails on the first id that appears twice. */
    public static void requireUnique(Collection<String> ids, String what) {
        Set<String> seen = new HashSet<>();
        for (String id : ids) {
            if (!seen.add(id)) {
                throw new IllegalArgumentException("Two " + what + " share the id " + id);
            }
        }
    }
}
