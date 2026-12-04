package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.Checks;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Everything the engine needs for one recommendation. The date is always passed in: the engine
 * has no clock.
 *
 * @param repertoire the piper's tunes, formats and fixed sets
 * @param plans the piper's session plans
 * @param settings the usual length and optional target date
 * @param log everything played so far; nothing in it may be after {@code date}
 * @param date tonight's date
 * @param length tonight's length, which may differ from the usual one
 * @param sessionPlanId a plan the piper picked; empty for the next one in the rotation
 */
public record RecommendationRequest(
        Repertoire repertoire,
        List<SessionPlan> plans,
        Settings settings,
        PracticeLog log,
        LocalDate date,
        Duration length,
        Optional<String> sessionPlanId) {

    public RecommendationRequest {
        Objects.requireNonNull(repertoire, "A request needs a repertoire");
        Objects.requireNonNull(settings, "A request needs settings");
        Objects.requireNonNull(log, "A request needs a log; use PracticeLog.EMPTY");
        Objects.requireNonNull(date, "A request needs a date");
        Checks.requirePositive(length, "Tonight's length must be above zero");
        Objects.requireNonNull(sessionPlanId, "Use Optional.empty() for the next plan in the rotation");
        Checks.requireNotEmpty(plans, "A request needs at least one session plan");
        plans = List.copyOf(plans);
        Checks.requireUnique(plans.stream().map(SessionPlan::id).toList(), "session plans");
        if (plans.stream().map(SessionPlan::position).distinct().count() != plans.size()) {
            throw new IllegalArgumentException("Two session plans share a position in the rotation");
        }
        plans.forEach(plan -> requireKnownReferences(plan, repertoire));
        for (LoggedSession session : log.sessions()) {
            if (session.date().isAfter(date)) {
                throw new IllegalArgumentException("The log has a session after " + date + ": " + session.date());
            }
        }
        if (sessionPlanId.isPresent()) {
            plan(plans, sessionPlanId.get()); // Fails if there is no such plan.
        }
    }

    /** A request for tonight at the usual length, with the next plan in the rotation. */
    public static RecommendationRequest usual(
            Repertoire repertoire, List<SessionPlan> plans, Settings settings, PracticeLog log, LocalDate date) {
        return new RecommendationRequest(repertoire, plans, settings, log, date, settings.usualLength(),
                Optional.empty());
    }

    /** The plan with this id. */
    public SessionPlan plan(String id) {
        return plan(plans, id);
    }

    private static SessionPlan plan(List<SessionPlan> plans, String id) {
        return plans.stream()
                .filter(plan -> plan.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No session plan with the id " + id));
    }

    private static void requireKnownReferences(SessionPlan plan, Repertoire repertoire) {
        for (Block block : plan.blocks()) {
            requireKnown(block.kind(), repertoire, "Session plan " + plan.id() + " uses");
        }
    }

    /** Fails if the kind names a format or fixed set the repertoire doesn't have. */
    static void requireKnown(ItemKind kind, Repertoire repertoire, String messageStart) {
        switch (kind) {
            case ItemKind.OfFormat(String formatId) when repertoire.format(formatId).isEmpty() ->
                    throw new IllegalArgumentException(messageStart + " an unknown format: " + formatId);
            case ItemKind.NamedFixedSet(String setId) when repertoire.fixedSet(setId).isEmpty() ->
                    throw new IllegalArgumentException(messageStart + " an unknown fixed set: " + setId);
            default -> {
                // Groups and "any fixed set" refer to nothing by id.
            }
        }
    }
}
