package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Settings;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The target-date rule: in the 14 days up to and including the date, everything in rotation gets
 * at least one play. {@link SessionBuilder} moves what still needs a play to the front of its type;
 * this class works out what to offer and what is still to play.
 */
final class DateCoverage {

    static final int FINAL_DAYS = 14;

    private DateCoverage() {
    }

    /**
     * The first of the final 14 days of the date in charge (the nearest still to come), if
     * {@code date} falls within them. With dates close together the next one's fortnight begins
     * before the last one, so plays since then count for it: nothing is asked for twice.
     */
    static Optional<LocalDate> finalDaysStart(Settings settings, LocalDate date) {
        return settings.inCharge(date)
                .map(target -> target.minusDays(FINAL_DAYS - 1))
                .filter(start -> !date.isBefore(start));
    }

    /**
     * The report for tonight, assuming the piper plays {@code tonight}: the session built from
     * {@code counts} for the plan's {@code blocks}.
     */
    static Optional<DateReport> report(
            RecommendationRequest request, List<Block> blocks, List<Integer> counts, Session tonight) {
        Optional<LocalDate> start = finalDaysStart(request.settings(), request.date());
        if (start.isEmpty()) {
            return Optional.empty();
        }
        LocalDate target = request.settings().inCharge(request.date()).orElseThrow();
        Repertoire repertoire = request.repertoire();
        PlayHistory history = PlayHistory.of(request.log(), request.date());

        // What tonight's session plays, and so has room for: its tunes and their types, its fixed sets.
        Set<String> tunesTonight = new HashSet<>();
        Set<TuneType> typesTonight = EnumSet.noneOf(TuneType.class);
        Set<String> fixedSetsTonight = new HashSet<>();
        for (PracticeItem item : tonight.items()) {
            if (item instanceof PracticeItem.FixedSetItem set) {
                // A set's tunes are played tonight too; the set gives no room for its types.
                fixedSetsTonight.add(set.fixedSet().id());
                item.tunes().forEach(tune -> tunesTonight.add(tune.id()));
            } else {
                item.tunes().forEach(tune -> {
                    tunesTonight.add(tune.id());
                    typesTonight.add(tune.type());
                });
            }
        }
        // Only an "any fixed set" block can pick up the other sets in later sessions.
        boolean anyFixedSetTonight = false;
        for (int i = 0; i < blocks.size(); i++) {
            if (counts.get(i) > 0 && blocks.get(i).kind() instanceof ItemKind.AnyFixedSet) {
                anyFixedSetTonight = true;
            }
        }

        List<Tune> tunesNeeded = repertoire.tunes().stream()
                .filter(Tune::inRotation)
                .filter(tune -> !tunesTonight.contains(tune.id()))
                .filter(tune -> !history.tunePlayedSince(tune.id(), start.get()))
                .toList();
        List<FixedSet> setsNeeded = repertoire.fixedSets().stream()
                .filter(FixedSet::inRotation)
                .filter(set -> !fixedSetsTonight.contains(set.id()))
                .filter(set -> !history.fixedSetPlayedSince(set.id(), start.get()))
                .toList();

        // Tunes of a type tonight's session doesn't have are offered as an extra group per type;
        // the rest come to the front of their type in later sessions.
        List<PracticeItem> offered = new ArrayList<>();
        for (TuneType type : TuneType.values()) {
            List<Tune> ofType = tunesNeeded.stream().filter(tune -> tune.type() == type).toList();
            if (!ofType.isEmpty() && !typesTonight.contains(type)) {
                offered.add(new PracticeItem.Group(type, ofType));
            }
        }
        List<Tune> tunesStillToPlay = tunesNeeded.stream().filter(tune -> typesTonight.contains(tune.type())).toList();

        List<FixedSet> setsStillToPlay = List.of();
        if (anyFixedSetTonight) {
            setsStillToPlay = setsNeeded;
        } else {
            setsNeeded.forEach(set -> offered.add(new PracticeItem.FixedSetItem(set, repertoire.tunesOf(set))));
        }

        long daysLeft = ChronoUnit.DAYS.between(request.date(), target);
        Duration timeLeft = request.settings().usualLength().multipliedBy(daysLeft);
        Duration stillToPlay = tunesStillToPlay.stream().map(Tune::length).reduce(Duration.ZERO, Duration::plus)
                .plus(setsStillToPlay.stream().map(repertoire::lengthOf).reduce(Duration.ZERO, Duration::plus));
        boolean fits = stillToPlay.compareTo(timeLeft) <= 0;

        // The next date after this one, when it falls in the same fortnight, for Tonight's small line.
        Optional<LocalDate> next = request.settings().dates().stream()
                .filter(other -> other.isAfter(target) && other.isBefore(target.plusDays(FINAL_DAYS)))
                .findFirst();
        return Optional.of(new DateReport(target, daysLeft, offered, tunesStillToPlay, setsStillToPlay, fits, next));
    }
}
