package io.github.connor2110.pipepractice.engine.log;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Everything the piper has logged, oldest first. Recommendations come from this log alone, never
 * from earlier recommendations.
 */
public record PracticeLog(List<LoggedSession> sessions) {

    public static final PracticeLog EMPTY = new PracticeLog(List.of());

    public PracticeLog {
        sessions = List.copyOf(sessions);
        for (int i = 1; i < sessions.size(); i++) {
            if (sessions.get(i).date().isBefore(sessions.get(i - 1).date())) {
                throw new IllegalArgumentException("The log must be in date order, oldest first");
            }
        }
    }

    /** This log with one more session at the end. */
    public PracticeLog append(LoggedSession session) {
        List<LoggedSession> longer = new ArrayList<>(sessions);
        longer.add(session);
        return new PracticeLog(longer);
    }

    /**
     * The plan of the most recent session that followed one. Off-plan sessions are skipped, and so
     * is a session stopped before anything was played: only what was played counts (PLAN.md §5).
     * A session with no items at all (its plan had nothing to play) still moves the rotation on, or
     * that plan would come round every night.
     */
    public Optional<String> lastSessionPlanId() {
        return sessions.reversed().stream()
                .filter(session -> !session.stoppedBeforeAnythingWasPlayed())
                .flatMap(session -> session.sessionPlanId().stream())
                .findFirst();
    }
}
