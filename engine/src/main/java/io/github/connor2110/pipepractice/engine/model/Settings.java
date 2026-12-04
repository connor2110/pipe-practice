package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * The piper's settings.
 *
 * @param usualLength their usual session length; a longer session tonight is what prompts the
 *     engine to suggest extra items
 * @param targetDate an optional date (a competition, say): everything gets played at least once in
 *     the 14 days up to and including it
 */
public record Settings(Duration usualLength, Optional<LocalDate> targetDate) {

    public Settings {
        Checks.requirePositive(usualLength, "The usual session length must be above zero");
        Objects.requireNonNull(targetDate, "Use Optional.empty() for no target date");
    }

    /** Settings with no target date. */
    public static Settings usualLength(Duration usualLength) {
        return new Settings(usualLength, Optional.empty());
    }
}
