package io.github.connor2110.pipepractice.engine.model;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The piper's settings.
 *
 * @param usualLength their usual session length; a longer session tonight is what prompts the
 *     engine to suggest extra items
 * @param dates the dates to be ready for (competitions, say), soonest first; any number, or none.
 *     On a given night the one in charge is the nearest still to come ({@link #inCharge}): in the
 *     14 days up to and including it, everything gets played at least once (Connor, 11 Dec 2026:
 *     several dates instead of one; the rule for each is unchanged)
 * @param rest the rest between every two items of a session, which counts towards its time
 *     (PLAN.md section 9); zero for none
 */
public record Settings(Duration usualLength, List<LocalDate> dates, Duration rest) {

    public Settings {
        Checks.requirePositive(usualLength, "The usual session length must be above zero");
        Objects.requireNonNull(dates, "Use an empty list for no dates");
        Objects.requireNonNull(rest, "Use Duration.ZERO for no rests");
        if (rest.isNegative()) {
            throw new IllegalArgumentException("A rest can't be shorter than nothing");
        }
        dates = dates.stream().map(date -> Objects.requireNonNull(date, "A date can't be missing")).distinct().sorted()
                .toList();
    }

    /** Settings with at most one date, as before several dates. */
    public Settings(Duration usualLength, Optional<LocalDate> targetDate, Duration rest) {
        this(usualLength, Objects.requireNonNull(targetDate, "Use Optional.empty() for no target date").stream().toList(),
                rest);
    }

    /** Settings with at most one date and no rests between items. */
    public Settings(Duration usualLength, Optional<LocalDate> targetDate) {
        this(usualLength, targetDate, Duration.ZERO);
    }

    /** Settings with no dates and no rests. */
    public static Settings usualLength(Duration usualLength) {
        return new Settings(usualLength, Optional.empty());
    }

    /** The first of the dates, if there are any: with one date, that date. */
    public Optional<LocalDate> targetDate() {
        return dates.stream().findFirst();
    }

    /** The date in charge on this night: the nearest on or after it, if there's one. */
    public Optional<LocalDate> inCharge(LocalDate night) {
        return dates.stream().filter(date -> !date.isBefore(night)).findFirst();
    }
}
