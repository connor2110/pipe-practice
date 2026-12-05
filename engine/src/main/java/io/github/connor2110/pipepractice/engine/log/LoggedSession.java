package io.github.connor2110.pipepractice.engine.log;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One practice session as the piper logged it.
 *
 * @param date the day it was played
 * @param sessionPlanId the plan it followed; empty for an off-plan session, which doesn't move the
 *     plan rotation on
 * @param items what was played
 */
public record LoggedSession(LocalDate date, Optional<String> sessionPlanId, List<PlayedItem> items) {

    public LoggedSession {
        Objects.requireNonNull(date, "A logged session needs a date");
        Objects.requireNonNull(sessionPlanId, "Use Optional.empty() for an off-plan session");
        items = List.copyOf(items);
    }

    /**
     * Started but stopped before anything was played: it has items, and none of their tunes were
     * played. With log as you go, the app stores a session as soon as it starts.
     */
    public boolean stoppedBeforeAnythingWasPlayed() {
        return !items.isEmpty() && items.stream().allMatch(item -> item.playedTuneIds().isEmpty());
    }
}
