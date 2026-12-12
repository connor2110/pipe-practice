package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Change;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges.Line;
import io.github.connor2110.pipepractice.api.plan.PlanService;
import io.github.connor2110.pipepractice.api.session.ItemBody;
import io.github.connor2110.pipepractice.api.session.RecommendController;
import io.github.connor2110.pipepractice.api.session.RecommendController.RecommendRequest;
import io.github.connor2110.pipepractice.api.session.RecommendController.RecommendationBody;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Tonight's session through the assistant (builder note 33; Connor, 8 Dec 2026, chose the narrow
 * way): a length and a plan for tonight, and Birl's engine's own choice of tunes for them, shown
 * first. The yes opens it in Tonight; nothing is saved until the piper starts it there, so there's
 * no Undo. Swapping or filling a tune stays on the Tonight screen, which holds the session.
 */
@Service
public class TonightChanges {

    static final String TONIGHT = "TONIGHT";

    static boolean handles(String kind) {
        return kind.equals(TONIGHT);
    }

    /** What the app opens Tonight with: a length (null for the usual) and a plan (null for the next). */
    public record TonightAsk(Integer minutes, Long planId) {
    }

    private final PiperChanges shared;
    private final RecommendController recommender;
    private final PlanService plans;
    private final ObjectMapper json;

    TonightChanges(PiperChanges shared, RecommendController recommender, PlanService plans, ObjectMapper json) {
        this.shared = shared;
        this.recommender = recommender;
        this.plans = plans;
        this.json = json;
    }

    /** Proposes tonight with this length and plan, showing the engine's choice for them. */
    public Proposals.Proposal propose(Integer minutes, Long planId, LocalDate today) {
        if (minutes != null && (minutes < 5 || minutes > 600)) {
            throw new IllegalArgumentException("Tonight can be 5 to 600 minutes");
        }
        if (planId != null && plans.list().stream().noneMatch(plan -> plan.id() == planId)) {
            throw new IllegalArgumentException("No plan with id " + planId + " (list_plans)");
        }
        RecommendationBody tonight = recommender.recommend(new RecommendRequest(today, minutes, planId));
        List<Line> lines = tonight.items().stream()
                .map(item -> new Line(label(item), "", item.tunes().stream().map(ItemBody.TuneBody::name)
                        .collect(Collectors.joining(", "))))
                .toList();
        int total = tonight.totalSeconds();
        // The engine's own total, rests included (builder note 41: the card was clearer with it).
        String title = "Tonight: " + tonight.plan().name() + ", " + Math.round(tonight.lengthSeconds() / 60.0) + " minutes"
                + " (about " + total / 60 + ":" + String.format("%02d", total % 60) + " with rests)";
        TonightAsk ask = new TonightAsk(minutes, planId);
        Proposals.Proposal saved = shared.save(TONIGHT, ask, new Change(title, "Open in Tonight", lines));
        return new Proposals.Proposal(saved.id(), saved.kind(), null, null, null, null, saved.change(), ask);
    }

    /**
     * An item's name on the card. A TYPE item's is the app's own ("3/4 marches"), so it takes
     * capitals as a name standing alone ("3/4 Marches", builder note 62); a set's or a format's may
     * be the piper's, and a timed block's label is, so those are left as they are.
     */
    private static String label(ItemBody item) {
        if (item.name() != null && !item.name().isBlank()) {
            return item.kind() == ItemBody.Kind.TYPE ? PiperChanges.titleCase(item.name()) : item.name();
        }
        return switch (item.kind()) {
            case TYPE -> item.type() == null ? "Tunes" : PiperChanges.titleCase(item.type().displayName());
            case FIXED_SET -> "Fixed Set";
            case FORMAT -> item.format() == null ? "Format" : item.format();
            case TIMED -> "Timed";
        };
    }

    /** The app opens Tonight with it: nothing is saved here. */
    Proposals.Done apply(ProposalEntity proposal) {
        json.readValue(proposal.getPayload(), TonightAsk.class);
        proposal.applied("{}");
        return new Proposals.Done("Tonight's session is open in Tonight. Nothing is saved until you start it.", 0,
                List.of());
    }

    Proposals.Done undo(ProposalEntity proposal) {
        throw new ConflictException("There's nothing to undo: Tonight's session isn't saved until you start it");
    }
}
