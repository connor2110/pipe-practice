package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The recommendation engine. Given the repertoire, the session plans, the log, tonight's date and
 * length, it recommends what to play. It is deterministic: the same request always gives the same
 * recommendation.
 */
public final class Recommender {

    private final LengthFitter lengthFitter;

    /** A recommender using the drop and add order Connor decided. */
    public Recommender() {
        this(new ProtectedKindsFitter());
    }

    public Recommender(LengthFitter lengthFitter) {
        this.lengthFitter = Objects.requireNonNull(lengthFitter);
    }

    public Recommendation recommend(RecommendationRequest request) {
        SessionPlan plan = request.sessionPlanId()
                .map(request::plan)
                .orElseGet(() -> PlanRotation.next(request.plans(), request.log()));
        SessionBuilder builder = new SessionBuilder(request, plan.blocks());

        List<Integer> planned = plan.blocks().stream().map(Block::count).toList();
        Session session = builder.build(planned);

        List<Integer> suggested = suggestedCounts(request, plan, planned, session, builder);
        Optional<LengthSuggestion> lengthSuggestion = suggested.equals(planned)
                ? Optional.empty()
                : Optional.of(new LengthSuggestion(changes(plan, suggested), builder.build(suggested)));
        Session ifAccepted = lengthSuggestion.map(LengthSuggestion::session).orElse(session);

        List<PracticeItem> longerThanSession = session.items().stream()
                .filter(item -> item.length().compareTo(request.length()) > 0)
                .toList();
        Optional<DateReport> dateReport = DateCoverage.report(request, plan.blocks(), suggested, ifAccepted);
        // For a piper who declines the length suggestion: the date's report for the plan as planned.
        Optional<DateReport> asPlanned = lengthSuggestion.isEmpty()
                ? dateReport
                : DateCoverage.report(request, plan.blocks(), planned, session);

        return new Recommendation(plan, session, lengthSuggestion, longerThanSession, dateReport, asPlanned);
    }

    /**
     * "Fill in": tunes for an item the piper adds to tonight's session, such as another MSR or a
     * set of 3/4 marches. Picked by the same rules as a recommendation, with everything already in
     * {@code tonight} counting as played.
     *
     * @param tonight the session as the piper has it now, edits included
     * @return empty if nothing in rotation can fill it
     */
    public Optional<PracticeItem> fill(RecommendationRequest request, List<PracticeItem> tonight, ItemKind kind) {
        RecommendationRequest.requireKnown(kind, request.repertoire(), "Can't fill");
        return new SessionBuilder(request, List.of()).fillAfter(tonight, kind, Set.of());
    }

    /**
     * "Suggest a replacement": another item of the same kind for the one the piper removed, picked
     * as {@link #fill} would, avoiding the tunes (or fixed set) just removed while others are left.
     *
     * @param tonight the session as the piper has it now, still including the item to replace
     * @param index the position in {@code tonight} of the item to replace
     * @return empty if nothing different can take its place
     */
    public Optional<PracticeItem> replace(RecommendationRequest request, List<PracticeItem> tonight, int index) {
        PracticeItem removed = tonight.get(index);
        List<PracticeItem> rest = new ArrayList<>(tonight);
        rest.remove(index);
        Set<String> avoid = removed instanceof PracticeItem.FixedSetItem set
                ? Set.of(set.fixedSet().id())
                : removed.tunes().stream().map(Tune::id).collect(Collectors.toSet());
        return new SessionBuilder(request, List.of())
                .fillAfter(rest, removed.kind(), avoid)
                .filter(replacement -> !replacement.equals(removed));
    }

    /**
     * Drops are suggested whenever the plan is longer than tonight. Additions only when tonight is
     * longer than usual: otherwise the plan is what the piper designed, and spare time stays spare.
     */
    private List<Integer> suggestedCounts(
            RecommendationRequest request, SessionPlan plan, List<Integer> planned, Session session,
            SessionBuilder builder) {
        Duration length = request.length();
        boolean tooLong = session.total().compareTo(length) > 0;
        boolean longerThanUsual = length.compareTo(request.settings().usualLength()) > 0;
        if (!tooLong && !longerThanUsual) {
            return planned;
        }
        Need need = new Need(request.repertoire(), request.log(), request.date());
        LengthFitter.Fitting fitting = new LengthFitter.Fitting(
                plan.blocks(), builder::buildByBlock, need::of, length, request.settings().rest());
        return tooLong ? lengthFitter.shrink(fitting) : lengthFitter.grow(fitting);
    }

    private static List<LengthSuggestion.Change> changes(SessionPlan plan, List<Integer> suggested) {
        List<LengthSuggestion.Change> changes = new ArrayList<>();
        for (int i = 0; i < plan.blocks().size(); i++) {
            Block block = plan.blocks().get(i);
            if (block.count() != suggested.get(i)) {
                changes.add(new LengthSuggestion.Change(i, block, suggested.get(i)));
            }
        }
        return changes;
    }
}
