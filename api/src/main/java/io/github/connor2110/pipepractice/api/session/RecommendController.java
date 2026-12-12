package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.engine.DateReport;
import io.github.connor2110.pipepractice.engine.LengthSuggestion;
import io.github.connor2110.pipepractice.engine.PracticeItem;
import io.github.connor2110.pipepractice.engine.Recommendation;
import io.github.connor2110.pipepractice.engine.RecommendationRequest;
import io.github.connor2110.pipepractice.engine.Recommender;
import io.github.connor2110.pipepractice.engine.Session;
import io.github.connor2110.pipepractice.engine.Streaks;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tonight's recommendation, and the two edits the engine helps with: "fill in" an added item and
 * "suggest a replacement" for a removed one. The app sends its own date: the server has no say in
 * what "today" is for the piper.
 */
@RestController
@RequestMapping("/sessions/recommend")
public class RecommendController {

    /**
     * @param date the piper's date tonight
     * @param minutes tonight's length; leave it out for the usual length
     * @param sessionPlanId a plan the piper picked; leave it out for the next in the rotation
     */
    public record RecommendRequest(@NotNull LocalDate date, @Positive @Max(600) Integer minutes, Long sessionPlanId) {
    }

    public record PlanRef(long id, String name) {
    }

    /** One block of the plan going from its count to the suggested count. */
    record Change(int blockIndex, int from, int to) {
    }

    record Suggestion(List<Change> changes, List<ItemBody> items, int totalSeconds) {
    }

    /**
     * @param targetDate the date in charge tonight, and {@code targetName} its name
     * @param nextDate the next date after it, when it falls inside the same fortnight (fewer than 14
     *     days later), and {@code nextName} its name; both null otherwise. For Tonight's small line:
     *     "Then Christmas concert, 3 days later" (builder note 54).
     */
    record DateBody(LocalDate targetDate, String targetName, long daysLeft, List<ItemBody> offeredAdditions,
            List<Long> tunesStillToPlay, List<Long> fixedSetsStillToPlay, boolean fitsInTimeLeft,
            LocalDate nextDate, String nextName) {
    }

    record StreaksBody(int current, int longest) {
    }

    /**
     * @param items the plan as designed, its tunes chosen
     * @param notices plain-English notes, such as a block nothing in rotation can fill
     * @param suggestion whole items to drop or add for tonight's length; null if none
     * @param longerThanSession items longer on their own than the whole session
     * @param dateReport only in the 14 days up to a date to be ready for; for the session with the
     *     length suggestion taken, if there is one
     * @param dateReportAsPlanned the same for the plan as planned, for a piper who declines the
     *     length suggestion; the same as {@code dateReport} when there is no suggestion
     * @param totalSeconds the items' time and a rest between every two of them
     * @param restSeconds the rest between every two items, from Settings (0 for none)
     */
    public record RecommendationBody(PlanRef plan, int lengthSeconds, List<ItemBody> items, int totalSeconds,
            List<String> notices, Suggestion suggestion, List<ItemBody> longerThanSession, DateBody dateReport,
            DateBody dateReportAsPlanned, StreaksBody streaks, int restSeconds) {
    }

    /** Tonight's items as the app has them now, and either the item to replace or the kind to add. */
    record FillRequest(@NotNull LocalDate date, @Valid @NotNull List<@NotNull ItemBody> items,
            @NotNull ItemBody.Kind kind, String format, TuneType type, @Positive @Max(20) Integer size,
            Long fixedSetId) {
    }

    record ReplaceRequest(@NotNull LocalDate date, @Valid @NotNull List<@NotNull ItemBody> items,
            @NotNull @PositiveOrZero Integer index) {
    }

    /** The item, or null when nothing in rotation (or nothing different) can take its place. */
    record ItemAnswer(ItemBody item) {
    }

    private final PracticeData data;
    private final Recommender recommender = new Recommender();

    RecommendController(PracticeData data) {
        this.data = data;
    }

    /** Tonight's recommendation; the assistant (builder note 33) asks the engine through here too. */
    @PostMapping
    public RecommendationBody recommend(@Valid @RequestBody RecommendRequest body) {
        PracticeData.Snapshot snapshot = data.asOf(body.date());
        Duration length = body.minutes() == null
                ? snapshot.settings().usualLength()
                : Duration.ofMinutes(body.minutes());
        RecommendationRequest request = new RecommendationRequest(snapshot.repertoire(), snapshot.plans(),
                snapshot.settings(), snapshot.log(), body.date(), length,
                Optional.ofNullable(body.sessionPlanId()).map(String::valueOf));
        Recommendation recommendation = recommender.recommend(request);

        Session session = recommendation.session();
        return new RecommendationBody(
                new PlanRef(Long.parseLong(recommendation.plan().id()), recommendation.plan().name()),
                (int) length.toSeconds(),
                items(session.items()),
                (int) session.total().toSeconds(),
                session.notices(),
                recommendation.lengthSuggestion().map(suggestion -> suggestion(recommendation, suggestion)).orElse(null),
                items(recommendation.longerThanSession()),
                recommendation.dateReport().map(report -> date(report, snapshot)).orElse(null),
                recommendation.dateReportAsPlanned().map(report -> date(report, snapshot)).orElse(null),
                streaks(Streaks.of(snapshot.log(), body.date())),
                (int) snapshot.settings().rest().toSeconds());
    }

    @PostMapping("/fill")
    ItemAnswer fill(@Valid @RequestBody FillRequest body) {
        PracticeData.Snapshot snapshot = data.asOf(body.date());
        ItemKind kind = switch (body.kind()) {
            case FORMAT -> new ItemKind.OfFormat(String.valueOf(body.format()));
            case TYPE -> {
                if (body.type() == null) {
                    throw new IllegalArgumentException("Adding tunes of a type needs the type");
                }
                yield new ItemKind.OfType(body.type(), body.size() == null ? 1 : body.size());
            }
            case FIXED_SET -> body.fixedSetId() == null
                    ? new ItemKind.AnyFixedSet()
                    : new ItemKind.NamedFixedSet(String.valueOf(body.fixedSetId()));
            case TIMED -> throw new IllegalArgumentException("A timed block has no tunes to fill in");
        };
        List<PracticeItem> tonight = body.items().stream().map(item -> item.toEngine(snapshot.repertoire())).toList();
        return new ItemAnswer(recommender.fill(request(snapshot, body.date()), tonight, kind)
                .map(ItemBody::of).orElse(null));
    }

    @PostMapping("/replace")
    ItemAnswer replace(@Valid @RequestBody ReplaceRequest body) {
        PracticeData.Snapshot snapshot = data.asOf(body.date());
        List<PracticeItem> tonight = body.items().stream().map(item -> item.toEngine(snapshot.repertoire())).toList();
        if (body.index() >= tonight.size()) {
            throw new IllegalArgumentException("Tonight has no item " + body.index());
        }
        if (tonight.get(body.index()) instanceof PracticeItem.Timed) {
            throw new IllegalArgumentException("A timed block has no tunes to swap");
        }
        return new ItemAnswer(recommender.replace(request(snapshot, body.date()), tonight, body.index())
                .map(ItemBody::of).orElse(null));
    }

    /** A request for fill and replace: they need the repertoire, log, settings and date, not a length or plan. */
    private static RecommendationRequest request(PracticeData.Snapshot snapshot, LocalDate date) {
        if (snapshot.plans().isEmpty()) {
            throw new IllegalArgumentException("Add a session plan first");
        }
        return RecommendationRequest.usual(snapshot.repertoire(), snapshot.plans(), snapshot.settings(), snapshot.log(),
                date);
    }

    private static List<ItemBody> items(List<PracticeItem> items) {
        return items.stream().map(ItemBody::of).toList();
    }

    private static Suggestion suggestion(Recommendation recommendation, LengthSuggestion suggestion) {
        List<Change> changes = suggestion.changes().stream()
                .map(change -> new Change(change.blockIndex(), change.block().count(), change.suggestedCount()))
                .toList();
        return new Suggestion(changes, items(suggestion.session().items()),
                (int) suggestion.session().total().toSeconds());
    }

    private static DateBody date(DateReport report, PracticeData.Snapshot snapshot) {
        LocalDate next = report.nextDate().orElse(null);
        return new DateBody(report.targetDate(), snapshot.nameOf(report.targetDate()), report.daysLeft(),
                items(report.offeredAdditions()),
                report.tunesStillToPlay().stream().map(Tune::id).map(Long::parseLong).toList(),
                report.setsStillToPlay().stream().map(FixedSet::id).map(Long::parseLong).toList(),
                report.fitsInTimeLeft(), next, next == null ? null : snapshot.nameOf(next));
    }

    private static StreaksBody streaks(Streaks streaks) {
        return new StreaksBody(streaks.current(), streaks.longest());
    }
}
