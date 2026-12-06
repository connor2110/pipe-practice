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
 * @param rest the rest between every two items of a session, which counts towards its time
 *     (PLAN.md section 9); zero for none
 */
public record Settings(Duration usualLength, Optional<LocalDate> targetDate, Duration rest) {

    public Settings {
        Checks.requirePositive(usualLength, "The usual session length must be above zero");
        Objects.requireNonNull(targetDate, "Use Optional.empty() for no target date");
        Objects.requireNonNull(rest, "Use Duration.ZERO for no rests");
        if (rest.isNegative()) {
            throw new IllegalArgumentException("A rest can't be shorter than nothing");
        }
    }

    /** Settings with no rests between items. */
    public Settings(Duration usualLength, Optional<LocalDate> targetDate) {
        this(usualLength, targetDate, Duration.ZERO);
    }

    /** Settings with no target date and no rests. */
    public static Settings usualLength(Duration usualLength) {
        return new Settings(usualLength, Optional.empty());
    }
}
