package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.Tuple;

/** Random but valid repertoires, session plans and logs for the property tests. */
final class Generators {

    /** The types the generated repertoires use: enough for MSRs, Hornpipe & Jigs and groups. */
    static final List<TuneType> TYPES = List.of(
            TuneType.MARCH_2_4, TuneType.STRATHSPEY, TuneType.REEL, TuneType.HORNPIPE, TuneType.JIG_6_8, TuneType.JIG_9_8, TuneType.JIG_12_8,
            TuneType.MARCH_3_4, TuneType.PIOBAIREACHD);

    private Generators() {
    }

    /** A repertoire with up to {@code maxPerType} tunes of each type and up to three fixed sets. */
    static Arbitrary<Repertoire> repertoires(int maxPerType) {
        List<Arbitrary<List<Tune>>> perType = TYPES.stream().map(type -> tunesOf(type, maxPerType)).toList();
        return Combinators.combine(perType)
                .as(lists -> lists.stream().flatMap(List::stream).toList())
                .flatMap(tunes -> fixedSets(tunes).map(sets -> new Repertoire(tunes, List.of(), sets)));
    }

    private static Arbitrary<List<Tune>> tunesOf(TuneType type, int max) {
        Arbitrary<Duration> length = type == TuneType.PIOBAIREACHD
                ? Arbitraries.of(PiobaireachdLength.class).map(PiobaireachdLength::length)
                : Arbitraries.integers().between(30, 240).map(Duration::ofSeconds);
        // About one tune in five is a focus tune (PLAN.md section 9), so the properties run
        // against the weighed tune balance too.
        Arbitrary<Boolean> focus = Arbitraries.integers().between(1, 5).map(n -> n == 1);
        // Keys too (PLAN.md section 9, tune keys), some left without one.
        Arbitrary<TuneKey> key = Arbitraries.of(TuneKey.values()).injectNull(0.3);
        return Combinators.combine(length, mostlyTrue(), focus, key).as(Tuple::of).list().ofMaxSize(max)
                .map(specs -> IntStream.range(0, specs.size())
                        .mapToObj(i -> new Tune(type.name() + "-" + (i + 1), type.displayName() + " " + (i + 1), type,
                                specs.get(i).get1(), "", specs.get(i).get2(), specs.get(i).get3(), specs.get(i).get4()))
                        .toList());
    }

    private static Arbitrary<List<FixedSet>> fixedSets(List<Tune> tunes) {
        if (tunes.isEmpty()) {
            return Arbitraries.just(List.of());
        }
        Arbitrary<List<String>> tuneIds = Arbitraries.of(tunes).map(Tune::id).list().ofMinSize(1).ofMaxSize(4);
        return Combinators.combine(tuneIds, mostlyTrue()).as(Tuple::of).list().ofMaxSize(3)
                .map(specs -> IntStream.range(0, specs.size())
                        .mapToObj(i -> new FixedSet("set-" + (i + 1), "Set " + (i + 1), specs.get(i).get1(),
                                specs.get(i).get2()))
                        .toList());
    }

    /** One to three plans, listed in a different order from their positions. */
    static Arbitrary<List<SessionPlan>> plans(Repertoire repertoire) {
        Arbitrary<Block> block = Combinators.combine(itemKinds(repertoire), Arbitraries.integers().between(1, 2))
                .as(Block::new);
        return block.list().ofMinSize(1).ofMaxSize(4).list().ofMinSize(1).ofMaxSize(3)
                .map(blockLists -> IntStream.range(0, blockLists.size())
                        .mapToObj(i -> new SessionPlan("plan-" + (i + 1), "Plan " + (i + 1),
                                (blockLists.size() - i) * 10, blockLists.get(i)))
                        .toList());
    }

    private static Arbitrary<ItemKind> itemKinds(Repertoire repertoire) {
        List<Arbitrary<? extends ItemKind>> kinds = new ArrayList<>(List.of(
                Arbitraries.just(new ItemKind.OfFormat(Format.MSR.id())),
                Arbitraries.just(new ItemKind.OfFormat(Format.HORNPIPE_AND_JIG.id())),
                Combinators.combine(Arbitraries.of(TYPES), Arbitraries.integers().between(1, 3)).as(ItemKind.OfType::new),
                Arbitraries.just(new ItemKind.AnyFixedSet())));
        if (!repertoire.fixedSets().isEmpty()) {
            kinds.add(Arbitraries.of(repertoire.fixedSets()).map(set -> new ItemKind.NamedFixedSet(set.id())));
        }
        return Arbitraries.oneOf(kinds);
    }

    /** Up to 15 sessions from the 40 days up to {@code date}, in date order, on and off plan. */
    static Arbitrary<PracticeLog> logs(Repertoire repertoire, List<SessionPlan> plans, LocalDate date) {
        Arbitrary<Optional<String>> planId = Arbitraries.oneOf(
                Arbitraries.of(plans).map(plan -> Optional.of(plan.id())),
                Arbitraries.just(Optional.empty()));
        Arbitrary<LoggedSession> session = Combinators.combine(
                        Arbitraries.integers().between(0, 40), planId, playedItemLists(repertoire))
                .as((daysAgo, plan, items) -> new LoggedSession(date.minusDays(daysAgo), plan, items));
        return session.list().ofMaxSize(15).map(sessions -> new PracticeLog(
                sessions.stream().sorted(Comparator.comparing(LoggedSession::date)).toList()));
    }

    /**
     * Up to four played items, each some tunes played or not (partial runs) or a fixed set. Empty
     * for a repertoire with nothing in it.
     */
    static Arbitrary<List<PlayedItem>> playedItemLists(Repertoire repertoire) {
        List<Arbitrary<? extends PlayedItem>> kinds = new ArrayList<>();
        if (!repertoire.tunes().isEmpty()) {
            Arbitrary<PlayedTune> tune = Combinators.combine(Arbitraries.of(repertoire.tunes()).map(Tune::id), mostlyTrue())
                    .as(PlayedTune::new);
            kinds.add(tune.list().ofMinSize(1).ofMaxSize(3).map(PlayedItem.TunesPlayed::new));
        }
        if (!repertoire.fixedSets().isEmpty()) {
            // A set's own tunes, each played or not (a partly played set).
            kinds.add(Arbitraries.of(repertoire.fixedSets()).flatMap(set -> mostlyTrue()
                    .list().ofSize(set.tuneIds().size())
                    .map(played -> new PlayedItem.FixedSetPlayed(set.id(), IntStream.range(0, played.size())
                            .mapToObj(i -> new PlayedTune(set.tuneIds().get(i), played.get(i)))
                            .toList()))));
        }
        if (kinds.isEmpty()) {
            return Arbitraries.just(List.of());
        }
        return Arbitraries.<PlayedItem>oneOf(kinds).list().ofMaxSize(4);
    }

    /**
     * A repertoire, its plans, settings with no target date and a rest between items (often none,
     * often the usual 2 minutes, otherwise any half minute up to 10), and a log, all consistent.
     */
    static Arbitrary<Scenario> scenarios(int maxPerType) {
        return repertoires(maxPerType).flatMap(repertoire -> plans(repertoire).flatMap(plans ->
                Combinators.combine(logs(repertoire, plans, Fixtures.TODAY), Arbitraries.integers().between(10, 60),
                                rests())
                        .as((log, minutes, rest) -> new Scenario(repertoire, plans,
                                new Settings(Duration.ofMinutes(minutes), Optional.empty(), rest), log))));
    }

    /** A rest between items, as the Settings screen offers: 0 to 10 minutes in half minutes. */
    static Arbitrary<Duration> rests() {
        return Arbitraries.frequencyOf(
                Tuple.of(1, Arbitraries.just(Duration.ZERO)),
                Tuple.of(1, Arbitraries.just(Duration.ofMinutes(2))),
                Tuple.of(1, Arbitraries.integers().between(1, 20).map(halves -> Duration.ofSeconds(30L * halves))));
    }

    /** As {@link #scenarios}, but with no fixed sets, so every play is one the engine chose. */
    static Arbitrary<Scenario> scenariosWithoutFixedSets(int maxPerType) {
        return repertoires(maxPerType)
                .map(repertoire -> new Repertoire(repertoire.tunes(), repertoire.formats(), List.of()))
                .flatMap(repertoire -> plans(repertoire).flatMap(plans ->
                        Arbitraries.integers().between(10, 60).map(minutes -> new Scenario(repertoire, plans,
                                Settings.usualLength(Duration.ofMinutes(minutes)), PracticeLog.EMPTY))));
    }

    private static Arbitrary<Boolean> mostlyTrue() {
        return Arbitraries.frequency(Tuple.of(9, true), Tuple.of(1, false));
    }

    record Scenario(Repertoire repertoire, List<SessionPlan> plans, Settings settings, PracticeLog log) {

        /** Tonight (Fixtures.TODAY) at the usual length, next plan in the rotation. */
        RecommendationRequest request() {
            return RecommendationRequest.usual(repertoire, plans, settings, log, Fixtures.TODAY);
        }

        RecommendationRequest request(Duration length) {
            return new RecommendationRequest(repertoire, plans, settings, log, Fixtures.TODAY, length, Optional.empty());
        }

        /** The same scenario with another rest between items. */
        Scenario withRest(Duration rest) {
            return new Scenario(repertoire, plans, new Settings(settings.usualLength(), settings.targetDate(), rest), log);
        }
    }
}
