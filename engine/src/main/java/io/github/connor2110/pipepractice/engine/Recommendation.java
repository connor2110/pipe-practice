package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import java.util.List;
import java.util.Optional;

/**
 * What the engine recommends for tonight. A recommendation, never an order: the piper edits it
 * freely and logs what was actually played.
 *
 * @param plan tonight's session plan
 * @param session the plan as the piper designed it, with the tunes chosen
 * @param lengthSuggestion whole items to drop (the plan is longer than tonight's length) or add
 *     (tonight is longer than usual); empty when nothing needs to change
 * @param longerThanSession items that are longer on their own than the whole session, named so
 *     they are never dropped silently
 * @param dateReport present only in the 14 days up to a target date; worked out for the session
 *     with the length suggestion taken, if there is one
 * @param dateReportAsPlanned the same for the plan as planned, for a piper who declines the length
 *     suggestion: it offers the tunes that only the declined items held. The same as
 *     {@code dateReport} when there is no length suggestion
 */
public record Recommendation(
        SessionPlan plan,
        Session session,
        Optional<LengthSuggestion> lengthSuggestion,
        List<PracticeItem> longerThanSession,
        Optional<DateReport> dateReport,
        Optional<DateReport> dateReportAsPlanned) {

    public Recommendation {
        longerThanSession = List.copyOf(longerThanSession);
    }

    /** The session the piper gets by accepting the length suggestion, if there is one. */
    public Session sessionIfAccepted() {
        return lengthSuggestion.map(LengthSuggestion::session).orElse(session);
    }
}
