package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.Generators.Scenario;
import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.statistics.Statistics;

/** The engine properties listed in PLAN.md section 5, checked against random inputs. */
class RecommenderProperties {

    private final Recommender recommender = new Recommender();

    @Provide
    Arbitrary<Scenario> scenarios() {
        return Generators.scenarios(6);
    }

    /** An empty log and no fixed sets: every play is one the engine chose. */
    @Provide
    Arbitrary<Scenario> freshScenarios() {
        return Generators.scenariosWithoutFixedSets(6);
    }

    @Provide
    Arbitrary<TuneType> types() {
        return Arbitraries.of(Generators.TYPES);
    }

    @Provide
    Arbitrary<Format> formats() {
        return Arbitraries.of(Format.BUILT_IN);
    }

    /** Whether every night so far played at most one of these tunes. */
    private static boolean atMostOneANight(PracticeLog log, List<Tune> tunes) {
        Set<String> ids = tunes.stream().map(Tune::id).collect(Collectors.toSet());
        return log.sessions().stream().allMatch(night -> night.items().stream()
                .mapToLong(item -> item.playedTuneIds().stream().filter(ids::contains).count()).sum() <= 1);
    }

    /**
     * Whether a tune shares its key with a tune of its type already in the item; a tune with no
     * key never does.
     */
    private static boolean clashes(Tune tune, List<Tune> earlier) {
        return tune.key() != null
                && earlier.stream().anyMatch(other -> other.type() == tune.type() && other.key() == tune.key());
    }

    // Tune keys (PLAN.md section 9), only in a set of tunes of one type: the set never takes a
    // tune in a key it already has while a free tune of the type just as far behind, in another
    // key or none, was there. Keys come before pairing variety (Connor, 5 Dec 2026). No date is
    // set, so the date rule can't decide first.
    @Property
    void aSetOfOneTypePrefersADifferentKeyAmongTunesEquallyBehind(@ForAll("scenarios") Scenario scenario,
            @ForAll("types") TuneType type, @ForAll @IntRange(min = 2, max = 4) int size) {
        SessionPlan plan = new SessionPlan("set", "Set", 1, List.of(new Block(new ItemKind.OfType(type, size), 1)));
        List<Tune> tunes = recommender.recommend(RecommendationRequest.usual(scenario.repertoire(), List.of(plan),
                        Settings.usualLength(Duration.ofHours(10)), scenario.log(), TODAY))
                .session().items().stream().findFirst().map(PracticeItem::tunes).orElse(List.of());
        boolean couldClash = false;
        for (int slot = 1; slot < tunes.size(); slot++) {
            List<Tune> earlier = tunes.subList(0, slot);
            Tune chosen = tunes.get(slot);
            int chosenPlays = weighed(scenario.log(), chosen, TODAY);
            List<Tune> rivals = scenario.repertoire().inRotation(type).stream()
                    .filter(other -> !earlier.contains(other))
                    .filter(other -> weighed(scenario.log(), other, TODAY) == chosenPlays)
                    .toList();
            couldClash |= rivals.stream().anyMatch(other -> clashes(other, earlier));
            if (clashes(chosen, earlier)) {
                assertThat(rivals).as("%s clashes with %s while an equally-behind tune in another key was free",
                        chosen, earlier).allMatch(other -> clashes(other, earlier));
            }
        }
        // Runs where a clash was possible at all, so a run that never reaches one shows.
        Statistics.label("a clash was possible").collect(couldClash);
        Statistics.label("a clash was possible").coverage(coverage -> coverage.check(true).count(n -> n > 0));
    }

    // Keys never count in a format's combination, such as an MSR (Connor, 5 Dec 2026): with keys
    // taken away, the same item comes.
    @Property
    void keysNeverChangeAFormatsCombination(@ForAll("scenarios") Scenario scenario, @ForAll("formats") Format format) {
        Repertoire keyless = new Repertoire(
                scenario.repertoire().tunes().stream().map(tune -> tune.inKey(null)).toList(),
                scenario.repertoire().formats(), scenario.repertoire().fixedSets());
        Scenario withoutKeys = new Scenario(keyless, scenario.plans(), scenario.settings(), scenario.log());

        assertThat(recommendFormat(scenario, format).map(PracticeItem::tunes).map(RecommenderProperties::ids))
                .isEqualTo(recommendFormat(withoutKeys, format).map(PracticeItem::tunes).map(RecommenderProperties::ids));
    }

    private static List<String> ids(List<Tune> tunes) {
        return tunes.stream().map(Tune::id).toList();
    }

    private static int gap(List<Integer> counts) {
        return counts.stream().max(Integer::compare).orElseThrow() - counts.stream().min(Integer::compare).orElseThrow();
    }

    /** A tune's plays as the tune balance weighs them: a focus tune's count half (PLAN.md section 9). */
    private static int weighed(PracticeLog log, Tune tune, LocalDate date) {
        return tune.weighedPlays(LogCounts.plays(log, tune.id(), date));
    }

    // If every recommendation is followed, no tune in rotation is more than one play behind
    // another of the same type while no play has yet dropped out of the 4-week window, and never
    // more than three after that (PLAN.md section 9: Connor, 5 Dec 2026, from a survey of 20,000
    // runs, where the worst was three, in about one run in 1,700). Lengths don't come into it. A type is checked
    // only on nights that play it (Connor, 5 Dec 2026): on a night without it, old plays can still
    // drop out unevenly, and nothing can make up for that until the type is next played. This is
    // about the plays the engine chooses: a fixed set always plays the same tunes and can put them
    // ahead, so no fixed set is played here. Plays are weighed (PLAN.md section 9, focus tunes): a
    // focus tune's share is twice the rest's, so the gap is counted in half-plays, an ordinary
    // tune's play being two and a focus tune's one. One half-play more is allowed: a night can't
    // always split its plays of a type 2:1. That holds while each night plays at most one tune of
    // the type. A night that plays several can't give a focus tune its second play until every
    // other tune of its type has had one (Connor's rules: never the same tune twice in an item
    // while another is free, and use every tune of a type before repeating one tonight), so its
    // share is then only as near as those nights allow, and no gap is claimed for its type.
    @Property(tries = 300)
    void followingEveryRecommendationNoTuneFallsBehind(
            @ForAll("freshScenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 70) int days) {
        follow(scenario, scenario.settings(), TODAY, days, false, (date, log) -> {
            boolean playsHaveDroppedOut = !date.isBefore(TODAY.plusDays(PlayHistory.BALANCE_WINDOW_DAYS));
            int allowedGap = playsHaveDroppedOut ? 3 : 1;
            for (TuneType type : typesPlayedTonight(scenario, log)) {
                List<Tune> tunes = scenario.repertoire().inRotation(type);
                if (tunes.isEmpty()) {
                    continue;
                }
                List<Integer> plays = tunes.stream().map(tune -> LogCounts.plays(log, tune.id(), date)).toList();
                List<Integer> weighed = tunes.stream().map(tune -> weighed(log, tune, date)).toList();
                if (tunes.stream().noneMatch(Tune::focus)) {
                    assertThat(gap(plays)).as("plays of each %s on %s: %s", type.displayName(), date, plays)
                            .isLessThanOrEqualTo(allowedGap);
                } else if (atMostOneANight(log, tunes)) {
                    assertThat(gap(weighed)).as("weighed plays of each %s on %s: %s", type.displayName(), date, weighed)
                            .isLessThanOrEqualTo(allowedGap * Tune.FOCUS_SHARE + 1);
                }
            }
        });
    }

    // A play older than 4 weeks never changes which tune is furthest behind, except as the
    // "longest since last played" tie-break.
    @Property
    void aPlayOlderThanFourWeeksOnlyActsAsATieBreak(
            @ForAll("scenarios") Scenario scenario, @ForAll("types") TuneType type,
            @ForAll @IntRange(min = 0, max = 100) int index, @ForAll @IntRange(min = 0, max = 200) int extraDaysOld) {
        List<Tune> candidates = scenario.repertoire().inRotation(type);
        Assume.that(!candidates.isEmpty());
        String oldTune = candidates.get(index % candidates.size()).id();
        List<LoggedSession> withOldPlay = new ArrayList<>();
        // Generated logs start at most 40 days back, so this goes first and keeps date order.
        withOldPlay.add(Fixtures.session(TODAY.minusDays(41 + extraDaysOld), null, Fixtures.played(oldTune)));
        withOldPlay.addAll(scenario.log().sessions());

        Tune without = onlyTune(recommendSingle(scenario, type, scenario.log()));
        Tune with = onlyTune(recommendSingle(scenario, type, new PracticeLog(withOldPlay)));

        assertThat(LogCounts.plays(scenario.log(), with.id(), TODAY))
                .isEqualTo(LogCounts.plays(scenario.log(), without.id(), TODAY));
    }

    // After off-plan sessions, the tune furthest behind in a type is in the next recommendation
    // that uses that type. (Generated logs mix on-plan, off-plan and partial sessions.)
    @Property
    void theTuneFurthestBehindIsInTheNextRecommendationThatUsesItsType(@ForAll("scenarios") Scenario scenario) {
        Recommendation recommendation = recommender.recommend(scenario.request());

        // The types the engine picked tunes for; a fixed set's tunes are in the session too.
        List<Tune> all = recommendation.session().items().stream().flatMap(item -> item.tunes().stream()).toList();
        Set<TuneType> typesPicked = soloTunes(recommendation.session()).stream().map(Tune::type).collect(Collectors.toSet());
        typesPicked.forEach(type -> {
            List<Tune> tonight = all.stream().filter(tune -> tune.type() == type).toList();
            Function<Tune, Integer> plays = tune -> weighed(scenario.log(), tune, TODAY);
            List<Tune> inRotation = scenario.repertoire().inRotation(type);
            int fewest = inRotation.stream().map(plays).min(Integer::compare).orElseThrow();
            List<Tune> furthestBehind = inRotation.stream().filter(tune -> plays.apply(tune) == fewest).toList();

            assertThat(tonight).anyMatch(furthestBehind::contains);
            if (furthestBehind.size() == 1) {
                assertThat(tonight).contains(furthestBehind.getFirst());
            }
        });
    }

    // A recommendation never goes over the chosen length.
    @Property
    void neverGoesOverTheChosenLength(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 120) int minutes) {
        Duration length = Duration.ofMinutes(minutes);

        Recommendation recommendation = recommender.recommend(scenario.request(length));

        assertThat(recommendation.sessionIfAccepted().total()).isLessThanOrEqualTo(length);
    }

    // A session's time is its items and one rest fewer than its items (PLAN.md section 9): none
    // before the first or after the last, and none at all for a single item.
    @Property
    void aSessionsTimeIsItsItemsAndOneRestFewer(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 120) int minutes) {
        Recommendation recommendation = recommender.recommend(scenario.request(Duration.ofMinutes(minutes)));

        for (Session session : List.of(recommendation.session(), recommendation.sessionIfAccepted())) {
            Duration items = session.items().stream().map(PracticeItem::length).reduce(Duration.ZERO, Duration::plus);
            Duration rests = scenario.settings().rest().multipliedBy(Math.max(0, session.items().size() - 1));
            assertThat(session.total()).isEqualTo(items.plus(rests));
        }
    }

    // Rests take time from the playing, so on a night no longer than usual they never let more
    // items in than the same night without them.
    @Property
    void restsNeverLetMoreItemsIn(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 120) int minutes) {
        Duration length = Duration.ofMinutes(minutes);
        Assume.that(length.compareTo(scenario.settings().usualLength()) <= 0);
        Statistics.label("rest").collect(scenario.settings().rest().isZero() ? "none" : "some");

        int withRests = recommender.recommend(scenario.request(length)).sessionIfAccepted().items().size();
        int without = recommender.recommend(scenario.withRest(Duration.ZERO).request(length)).sessionIfAccepted().items().size();

        assertThat(withRests).isLessThanOrEqualTo(without);
    }

    // The same inputs always produce the same recommendation.
    @Property
    void theSameInputsAlwaysGiveTheSameRecommendation(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 120) int minutes) {
        RecommendationRequest request = scenario.request(Duration.ofMinutes(minutes));

        assertThat(new Recommender().recommend(request)).isEqualTo(new Recommender().recommend(request));
    }

    // A combination respects its format: one tune per slot, of the right type, in order.
    @Property
    void aCombinationRespectsItsFormat(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 120) int minutes) {
        Recommendation recommendation = recommender.recommend(scenario.request(Duration.ofMinutes(minutes)));

        Stream.concat(recommendation.session().items().stream(), recommendation.sessionIfAccepted().items().stream())
                .filter(item -> item instanceof PracticeItem.Combination)
                .map(item -> (PracticeItem.Combination) item)
                .forEach(combination -> assertThat(combination.tunes()).extracting(Tune::type)
                        .containsExactlyElementsOf(combination.format().slots()));
    }

    // Pairing variety never overrides tune balance: it only chooses among tunes that are equally
    // behind. Each slot of a combination gets a tune with the fewest (weighed) plays of its type.
    @Property
    void pairingVarietyNeverOverridesTuneBalance(@ForAll("scenarios") Scenario scenario, @ForAll("formats") Format format) {
        Optional<PracticeItem> item = recommendFormat(scenario, format);
        Assume.that(item.isPresent());

        for (Tune chosen : item.get().tunes()) {
            int fewest = scenario.repertoire().inRotation(chosen.type()).stream()
                    .mapToInt(tune -> weighed(scenario.log(), tune, TODAY))
                    .min().orElseThrow();
            assertThat(weighed(scenario.log(), chosen, TODAY)).isEqualTo(fewest);
        }
    }

    // Two tunes are not played together again while an equally-behind tune with fewer past
    // pairings was available.
    @Property
    void noPairingIsRepeatedWhileAnEquallyBehindTuneWithFewerPairingsIsAvailable(
            @ForAll("scenarios") Scenario scenario, @ForAll("formats") Format format) {
        Optional<PracticeItem> item = recommendFormat(scenario, format);
        Assume.that(item.isPresent());
        List<Tune> tunes = item.get().tunes();
        PracticeLog log = scenario.log();

        for (int slot = 1; slot < tunes.size(); slot++) {
            List<Tune> earlier = tunes.subList(0, slot);
            Function<Tune, Integer> pairings = tune -> earlier.stream()
                    .mapToInt(other -> LogCounts.pairings(log, tune.id(), other.id(), TODAY)).sum();
            Tune chosen = tunes.get(slot);
            int chosenPlays = weighed(log, chosen, TODAY);

            for (Tune alternative : scenario.repertoire().inRotation(chosen.type())) {
                if (weighed(log, alternative, TODAY) == chosenPlays) {
                    assertThat(pairings.apply(alternative)).isGreaterThanOrEqualTo(pairings.apply(chosen));
                }
            }
        }
    }

    // With a date set, if the offered additions are accepted and the time allows it, every tune
    // is played in the final 14 days. Here the time always allows it: a long session, a small
    // repertoire, a session every day.
    @Property(tries = 200)
    void withADateEverythingInRotationIsPlayedInTheFinalFortnight(@ForAll("smallScenarios") Scenario scenario) {
        LocalDate target = TODAY.plusDays(13);
        Settings settings = new Settings(Duration.ofHours(10), Optional.of(target));

        PracticeLog log = follow(scenario, settings, TODAY, 14, true, (date, sofar) -> {
        });

        for (Tune tune : scenario.repertoire().tunes()) {
            if (tune.inRotation()) {
                assertThat(LogCounts.tunePlayedSince(log, tune.id(), TODAY)).as(tune.id()).isTrue();
            }
        }
        for (FixedSet set : scenario.repertoire().fixedSets()) {
            if (set.inRotation()) {
                assertThat(LogCounts.fixedSetPlayedInFullSince(log, set.id(), TODAY)).as(set.id()).isTrue();
            }
        }
    }

    @Provide
    Arbitrary<Scenario> smallScenarios() {
        return Generators.scenarios(4);
    }

    // With the same log, the next session plan is always the one after the plan last logged.
    @Property
    void theNextPlanIsAlwaysTheOneAfterThePlanLastLogged(@ForAll("scenarios") Scenario scenario) {
        List<SessionPlan> inOrder = scenario.plans().stream()
                .sorted(Comparator.comparingInt(SessionPlan::position)).toList();
        int lastIndex = scenario.log().lastSessionPlanId()
                .map(id -> inOrder.stream().map(SessionPlan::id).toList().indexOf(id))
                .orElse(-1);

        Recommendation tonight = recommender.recommend(scenario.request());
        assertThat(tonight.plan()).isEqualTo(inOrder.get((lastIndex + 1) % inOrder.size()));

        PracticeLog logged = scenario.log().append(asLogged(tonight, TODAY, tonight.sessionIfAccepted().items()));
        Recommendation tomorrow = recommender.recommend(new RecommendationRequest(scenario.repertoire(),
                scenario.plans(), scenario.settings(), logged, TODAY.plusDays(1), scenario.settings().usualLength(),
                Optional.empty()));
        assertThat(tomorrow.plan()).isEqualTo(inOrder.get((lastIndex + 2) % inOrder.size()));
    }

    // A tune appears twice in one recommendation only when every other tune of its type in
    // rotation is already in it.
    @Property
    void aTuneRepeatsOnlyWhenEveryOtherTuneOfItsTypeIsAlreadyIn(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 120) int minutes) {
        Recommendation recommendation = recommender.recommend(scenario.request(Duration.ofMinutes(minutes)));

        for (Session session : List.of(recommendation.session(), recommendation.sessionIfAccepted())) {
            // Repeats are among the tunes the engine picked; a fixed set's tunes are in the
            // session too, so they count as already in it.
            List<Tune> picked = soloTunes(session);
            List<Tune> all = session.items().stream().flatMap(item -> item.tunes().stream()).toList();
            for (Tune tune : picked) {
                if (picked.stream().filter(tune::equals).count() > 1) {
                    assertThat(all).containsAll(scenario.repertoire().inRotation(tune.type()));
                }
            }
        }
    }

    // Not listed in section 5, but follows from it: a set of three 3/4 marches has three different
    // tunes unless fewer than three are in rotation.
    @Property
    void anItemRepeatsATuneOnlyWhenItsTypeHasRunOut(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 120) int minutes) {
        Recommendation recommendation = recommender.recommend(scenario.request(Duration.ofMinutes(minutes)));

        Stream.concat(recommendation.session().items().stream(), recommendation.sessionIfAccepted().items().stream())
                .filter(item -> !(item instanceof PracticeItem.FixedSetItem))
                .forEach(item -> item.tunes().stream().collect(Collectors.groupingBy(Tune::type)).forEach((type, ofType) -> {
                    int available = scenario.repertoire().inRotation(type).size();
                    assertThat(ofType.stream().distinct().count()).isEqualTo(Math.min(ofType.size(), available));
                }));
    }

    // When dropping items to fit, a protected kind (MSR, piobaireachd, fixed set) the plan has is
    // never dropped entirely while anything else could go instead, and its extras go before
    // anything else.
    @Property
    void dropsKeepTheProtectedKindsUntilNothingElseIsLeft(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 1, max = 60) int minutes) {
        Recommendation recommendation = recommender.recommend(scenario.request(Duration.ofMinutes(minutes)));
        Assume.that(recommendation.lengthSuggestion().isPresent()
                && recommendation.lengthSuggestion().get().changes().stream().allMatch(c -> c.difference() < 0));
        Map<Optional<ProtectedKindsFitter.Protected>, Long> planned = byProtectedKind(recommendation.session());
        Map<Optional<ProtectedKindsFitter.Protected>, Long> kept = byProtectedKind(recommendation.sessionIfAccepted());
        boolean extrasKept = kept.entrySet().stream().anyMatch(e -> e.getKey().isPresent() && e.getValue() > 1);
        long othersPlanned = planned.getOrDefault(Optional.empty(), 0L);
        long othersKept = kept.getOrDefault(Optional.empty(), 0L);

        if (othersKept < othersPlanned) {
            assertThat(extrasKept).as("an other item went while a protected kind still had extras").isFalse();
        }
        for (var kind : planned.keySet()) {
            if (kind.isPresent() && !kept.containsKey(kind)) {
                assertThat(othersKept).as("%s went while other items were left", kind.get()).isZero();
                assertThat(extrasKept).as("%s went while extras were left", kind.get()).isFalse();
            }
        }
    }

    private static Map<Optional<ProtectedKindsFitter.Protected>, Long> byProtectedKind(Session session) {
        return session.items().stream()
                .collect(Collectors.groupingBy(item -> ProtectedKindsFitter.protectedKind(item.kind()),
                        Collectors.counting()));
    }

    // ---- Helpers ----

    /** The types of the tunes played in the log's last session, which is tonight's. */
    private static Set<TuneType> typesPlayedTonight(Scenario scenario, PracticeLog log) {
        return log.sessions().getLast().items().stream()
                .flatMap(item -> item instanceof PlayedItem.TunesPlayed(List<PlayedTune> tunes) ? tunes.stream() : Stream.empty())
                .filter(PlayedTune::played)
                .flatMap(played -> scenario.repertoire().tune(played.tuneId()).stream())
                .map(Tune::type)
                .collect(Collectors.toSet());
    }

    /** Plays the recommendation every day, logging it as played in full, and checks after each day. */
    private PracticeLog follow(Scenario scenario, Settings settings, LocalDate first, int days,
            boolean takeDateAdditions, java.util.function.BiConsumer<LocalDate, PracticeLog> check) {
        PracticeLog log = scenario.log();
        for (int day = 0; day < days; day++) {
            LocalDate date = first.plusDays(day);
            Recommendation recommendation = recommender.recommend(
                    RecommendationRequest.usual(scenario.repertoire(), scenario.plans(), settings, log, date));
            List<PracticeItem> items = new ArrayList<>(recommendation.sessionIfAccepted().items());
            if (takeDateAdditions) {
                recommendation.dateReport().ifPresent(report -> items.addAll(report.offeredAdditions()));
            }
            log = log.append(asLogged(recommendation, date, items));
            check.accept(date, log);
        }
        return log;
    }

    private static LoggedSession asLogged(Recommendation recommendation, LocalDate date, List<PracticeItem> items) {
        return new LoggedSession(date, Optional.of(recommendation.plan().id()),
                items.stream().map(PracticeItem::asPlayed).toList());
    }

    private Session recommendSingle(Scenario scenario, TuneType type, PracticeLog log) {
        SessionPlan single = new SessionPlan("single", "Single", 1, List.of(new Block(new ItemKind.OfType(type, 1), 1)));
        return recommender.recommend(RecommendationRequest.usual(
                scenario.repertoire(), List.of(single), scenario.settings(), log, TODAY)).session();
    }

    private Optional<PracticeItem> recommendFormat(Scenario scenario, Format format) {
        SessionPlan plan = new SessionPlan("one", "One", 1, List.of(new Block(new ItemKind.OfFormat(format.id()), 1)));
        return recommender.recommend(RecommendationRequest.usual(
                        scenario.repertoire(), List.of(plan), scenario.settings(), scenario.log(), TODAY))
                .session().items().stream().findFirst();
    }

    private static Tune onlyTune(Session session) {
        assertThat(session.items()).hasSize(1);
        return session.items().getFirst().tunes().getFirst();
    }

    /** The tunes of a session outside fixed sets, which are balanced separately. */
    private static List<Tune> soloTunes(Session session) {
        return session.items().stream()
                .filter(item -> !(item instanceof PracticeItem.FixedSetItem))
                .flatMap(item -> item.tunes().stream())
                .toList();
    }
}
