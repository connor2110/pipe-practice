package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.engine.PlanRotation;
import io.github.connor2110.pipepractice.engine.Progress;
import io.github.connor2110.pipepractice.engine.Streaks;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.NavigableSet;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Where everything stands on a date: plays in the last 4 weeks, when last played, which tunes and
 * sets are behind, the streak, and the plan next in the rotation. For the Repertoire and Progress
 * screens.
 */
@RestController
class ProgressController {

    /** @param behind in rotation and at least two plays short of the most-played tune of its type */
    record TuneProgressBody(long id, String name, TuneType type, boolean inRotation, int plays, LocalDate lastPlayed,
            boolean behind) {
    }

    record FixedSetProgressBody(long id, String name, boolean inRotation, int plays, LocalDate lastPlayed,
            boolean behind) {
    }

    record PlanRef(long id, String name) {
    }

    /** @param nextPlan null when there are no plans yet */
    record ProgressBody(RecommendController.StreaksBody streaks, PlanRef nextPlan, List<TuneProgressBody> tunes,
            List<FixedSetProgressBody> fixedSets) {
    }

    /**
     * Progress's calendar (DESIGN.md, "Practice calendar on Progress"): one month's practised dates.
     *
     * @param practised the month's dates with at least one tune played: the streak's own rule
     *     (Streaks.practisedDates), so the calendar and the streak always agree
     * @param firstPractised the first practised date ever, which the calendar goes no further back
     *     than; null before any
     */
    record CalendarBody(YearMonth month, List<LocalDate> practised, LocalDate firstPractised) {
    }

    private final PracticeData data;

    ProgressController(PracticeData data) {
        this.data = data;
    }

    @GetMapping("/progress")
    ProgressBody progress(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        PracticeData.Snapshot snapshot = data.asOf(date);
        Progress progress = Progress.of(snapshot.repertoire(), snapshot.log(), date);
        PlanRef next = null;
        if (!snapshot.plans().isEmpty()) {
            SessionPlan plan = PlanRotation.next(snapshot.plans(), snapshot.log());
            next = new PlanRef(Long.parseLong(plan.id()), plan.name());
        }
        return new ProgressBody(
                new RecommendController.StreaksBody(progress.streaks().current(), progress.streaks().longest()),
                next,
                progress.tunes().stream()
                        .map(tune -> new TuneProgressBody(Long.parseLong(tune.tune().id()), tune.tune().name(),
                                tune.tune().type(), tune.tune().inRotation(), tune.plays(),
                                tune.lastPlayed().orElse(null), tune.behind()))
                        .toList(),
                progress.fixedSets().stream()
                        .map(set -> new FixedSetProgressBody(Long.parseLong(set.fixedSet().id()), set.fixedSet().name(),
                                set.fixedSet().inRotation(), set.plays(), set.lastPlayed().orElse(null), set.behind()))
                        .toList());
    }

    /**
     * @param date today, as the app has it (the engine has no clock): nothing after it counts
     * @param month the month to show, as 2026-12; today's if left out
     */
    @GetMapping("/progress/calendar")
    CalendarBody calendar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) YearMonth month) {
        YearMonth shown = month == null ? YearMonth.from(date) : month;
        NavigableSet<LocalDate> practised = Streaks.practisedDates(data.asOf(date).log(), date);
        return new CalendarBody(shown,
                List.copyOf(practised.subSet(shown.atDay(1), true, shown.atEndOfMonth(), true)),
                practised.isEmpty() ? null : practised.first());
    }
}
