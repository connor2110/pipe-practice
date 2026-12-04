package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The recommendation engine. Given the repertoire, the session plans, the log, tonight's date and
 * length, it recommends what to play. It is deterministic: the same request always gives the same
 * recommendation.
 */
public final class Recommender {

    private final LengthFitter lengthFitter;

    /** A recommender using the current order for dropping and adding items. */
    public Recommender() {
        this(new ReduceThenDropFitter());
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

        List<Integer> suggested = suggestedCounts(request, planned, session, builder);
        Optional<LengthSuggestion> lengthSuggestion = suggested.equals(planned)
                ? Optional.empty()
                : Optional.of(new LengthSuggestion(changes(plan, suggested), builder.build(suggested)));
        Session ifAccepted = lengthSuggestion.map(LengthSuggestion::session).orElse(session);

        List<PracticeItem> longerThanSession = session.items().stream()
                .filter(item -> item.length().compareTo(request.length()) > 0)
                .toList();
        Optional<DateReport> dateReport = DateCoverage.report(request, plan.blocks(), suggested, ifAccepted);

        return new Recommendation(plan, session, lengthSuggestion, longerThanSession, dateReport);
    }

    /**
     * Drops are suggested whenever the plan is longer than tonight. Additions only when tonight is
     * longer than usual: otherwise the plan is what the piper designed, and spare time stays spare.
     */
    private List<Integer> suggestedCounts(
            RecommendationRequest request, List<Integer> planned, Session session, SessionBuilder builder) {
        Duration length = request.length();
        if (session.total().compareTo(length) > 0) {
            return lengthFitter.shrink(planned, builder::build, length);
        }
        if (length.compareTo(request.settings().usualLength()) > 0) {
            return lengthFitter.grow(planned, builder::build, length);
        }
        return planned;
    }

    private static List<LengthSuggestion.Change> changes(SessionPlan plan, List<Integer> suggested) {
        List<LengthSuggestion.Change> changes = new ArrayList<>();
        for (int i = 0; i < plan.blocks().size(); i++) {
            Block block = plan.blocks().get(i);
            if (block.count() != suggested.get(i)) {
                changes.add(new LengthSuggestion.Change(block, suggested.get(i)));
            }
        }
        return changes;
    }
}
