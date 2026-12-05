package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.group;
import static io.github.connor2110.pipepractice.engine.Fixtures.ids;
import static io.github.connor2110.pipepractice.engine.Fixtures.log;
import static io.github.connor2110.pipepractice.engine.Fixtures.msrs;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.repertoire;
import static io.github.connor2110.pipepractice.engine.Fixtures.request;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.set;
import static io.github.connor2110.pipepractice.engine.Fixtures.skipped;
import static io.github.connor2110.pipepractice.engine.Fixtures.tune;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static io.github.connor2110.pipepractice.engine.Fixtures.usual;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_2_4;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_3_4;
import static io.github.connor2110.pipepractice.engine.model.TuneType.PIOBAIREACHD;
import static io.github.connor2110.pipepractice.engine.model.TuneType.REEL;
import static io.github.connor2110.pipepractice.engine.model.TuneType.STRATHSPEY;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RecommenderTest {

    private final Recommender recommender = new Recommender();

    private static final Repertoire MSR_TUNES = repertoire(tunes(MARCH_2_4, 3), tunes(STRATHSPEY, 3), tunes(REEL, 3));

    @Nested
    class TuneBalance {

        @Test
        void picksTheTuneWithFewestPlaysInTheLastFourWeeks() {
            PracticeLog log = log(
                    session(TODAY.minusDays(3), null, played("reel-1")),
                    session(TODAY.minusDays(2), null, played("reel-1")),
                    session(TODAY.minusDays(1), null, played("reel-2")));

            Recommendation recommendation = recommender.recommend(
                    request(repertoire(tunes(REEL, 3)), plan("A", 1, group(REEL, 1, 1)), log));

            assertThat(ids(recommendation.session())).containsExactly("reel-3");
        }

        @Test
        void playsOlderThanFourWeeksDoNotCount() {
            PracticeLog log = log(
                    session(TODAY.minusDays(40), null, played("reel-1")),
                    session(TODAY.minusDays(30), null, played("reel-1")),
                    session(TODAY.minusDays(10), null, played("reel-2")));

            Recommendation recommendation = recommender.recommend(
                    request(repertoire(tunes(REEL, 2)), plan("A", 1, group(REEL, 1, 1)), log));

            assertThat(ids(recommendation.session())).containsExactly("reel-1");
        }

        @Test
        void amongEquallyBehindTunesTheLongestSinceLastPlayedComesFirst() {
            PracticeLog log = log(
                    session(TODAY.minusDays(40), null, played("reel-2")),
                    session(TODAY.minusDays(35), null, played("reel-1")));

            Recommendation recommendation = recommender.recommend(
                    request(repertoire(tunes(REEL, 2)), plan("A", 1, group(REEL, 1, 1)), log));

            assertThat(ids(recommendation.session())).containsExactly("reel-2");
        }

        @Test
        void aTuneIsRepeatedOnlyOnceEveryOtherTuneOfItsTypeIsInTheSession() {
            Recommendation recommendation = recommender.recommend(
                    request(repertoire(tunes(PIOBAIREACHD, 2)), plan("A", 1, group(PIOBAIREACHD, 1, 3)), PracticeLog.EMPTY));

            assertThat(ids(recommendation.session())).containsExactly("piobaireachd-1", "piobaireachd-2", "piobaireachd-1");
        }

        @Test
        void aSetDoesNotRepeatATuneWhileAnotherOfItsTypeIsFreeForThatSet() {
            // After the first set every 3/4 march has been played tonight; the second set still
            // takes three different ones.
            Recommendation recommendation = recommender.recommend(
                    request(repertoire(tunes(MARCH_3_4, 4)), plan("A", 1, group(MARCH_3_4, 3, 2)), PracticeLog.EMPTY));

            assertThat(recommendation.session().items())
                    .allSatisfy(set -> assertThat(ids(set)).doesNotHaveDuplicates());
        }

        @Test
        void aFarBehindTuneIsNotRepeatedWhileAnotherTuneOfItsTypeIsUnused() {
            PracticeLog log = log(session(TODAY.minusDays(1), null, played("reel-2", "reel-2", "reel-2")));

            Recommendation recommendation = recommender.recommend(
                    request(repertoire(tunes(REEL, 2)), plan("A", 1, group(REEL, 2, 1)), log));

            assertThat(ids(recommendation.session())).containsExactly("reel-1", "reel-2");
        }

        @Test
        void pausedTunesAreNeverRecommended() {
            List<Tune> reels = tunes(REEL, 2);
            Repertoire repertoire = repertoire(List.of(reels.get(0).paused(), reels.get(1)));

            Recommendation recommendation = recommender.recommend(
                    request(repertoire, plan("A", 1, group(REEL, 1, 2)), PracticeLog.EMPTY));

            assertThat(ids(recommendation.session())).containsExactly("reel-2", "reel-2");
        }
    }

    @Nested
    class PairingVariety {

        @Test
        void amongEquallyBehindTunesPrefersTheOnePairedLeastWithThoseAlreadyChosen() {
            PracticeLog log = log(
                    session(TODAY.minusDays(3), null, played("march-2-4-1", "strathspey-1", "reel-1")),
                    session(TODAY.minusDays(2), null, played("march-2-4-2", "strathspey-2", "reel-2")),
                    session(TODAY.minusDays(1), null, played("march-2-4-3", "strathspey-3", "reel-3")));

            Recommendation recommendation = recommender.recommend(request(MSR_TUNES, plan("A", 1, msrs(1)), log));

            // By recency alone this would be march 1, strathspey 1, reel 1 again.
            assertThat(ids(recommendation.session())).containsExactly("march-2-4-1", "strathspey-2", "reel-3");
        }

        @Test
        void neverOverridesTuneBalance() {
            PracticeLog log = log(
                    session(TODAY.minusDays(2), null, played("march-2-4-1", "strathspey-1")),
                    session(TODAY.minusDays(1), null, played("strathspey-2"), played("strathspey-2")));
            Repertoire repertoire = repertoire(tunes(MARCH_2_4, 1), tunes(STRATHSPEY, 2), tunes(REEL, 1));

            Recommendation recommendation = recommender.recommend(request(repertoire, plan("A", 1, msrs(1)), log));

            // Strathspey 1 has been played with march 1 before, but strathspey 2 has more plays.
            assertThat(ids(recommendation.session())).containsExactly("march-2-4-1", "strathspey-1", "reel-1");
        }

        @Test
        void onASixBySixBySixPoolTheFirstSixMsrsShareNoPairOfTunes() {
            Repertoire repertoire = repertoire(tunes(MARCH_2_4, 6), tunes(STRATHSPEY, 6), tunes(REEL, 6));
            SessionPlan plan = plan("A", 1, msrs(1));
            PracticeLog log = PracticeLog.EMPTY;
            Set<Set<String>> pairs = new HashSet<>();

            for (int night = 0; night < 6; night++) {
                LocalDate date = TODAY.plusDays(night);
                Recommendation recommendation = recommender.recommend(
                        RecommendationRequest.usual(repertoire, List.of(plan), usual(60), log, date));
                PracticeItem msr = recommendation.session().items().getFirst();
                List<String> ids = ids(msr);
                assertThat(pairs.add(Set.of(ids.get(0), ids.get(1)))).isTrue();
                assertThat(pairs.add(Set.of(ids.get(0), ids.get(2)))).isTrue();
                assertThat(pairs.add(Set.of(ids.get(1), ids.get(2)))).isTrue();
                log = log.append(new LoggedSession(date, Optional.of(plan.id()), List.of(msr.asPlayed())));
            }
        }
    }

    @Nested
    class FixedSets {

        private final Repertoire repertoire = new Repertoire(tunes(REEL, 2), List.of(), List.of(
                FixedSet.of("medley-1", "Medley 1", List.of("reel-1", "reel-2")),
                FixedSet.of("medley-2", "Medley 2", List.of("reel-1"))));

        @Test
        void anyFixedSetPicksTheMostBehindAndAPartlyPlayedSetStaysBehind() {
            PracticeLog log = log(session(TODAY.minusDays(1), null,
                    set("medley-1", tune("reel-1"), tune("reel-2")),
                    set("medley-2", skipped("reel-1"))));

            Recommendation recommendation = recommender.recommend(
                    request(repertoire, plan("A", 1, new Block(new ItemKind.AnyFixedSet(), 1)), log));

            assertThat(recommendation.session().items()).singleElement()
                    .isInstanceOfSatisfying(PracticeItem.FixedSetItem.class,
                            item -> assertThat(item.fixedSet().id()).isEqualTo("medley-2"));
        }

        @Test
        void playingAFixedSetCountsAsAPlayOfEachOfItsTunes() {
            PracticeLog log = log(
                    session(TODAY.minusDays(3), null, set("medley-2", tune("reel-1"))),
                    session(TODAY.minusDays(2), null, set("medley-2", tune("reel-1"))),
                    session(TODAY.minusDays(1), null, played("reel-2")));

            Recommendation recommendation = recommender.recommend(
                    request(repertoire, plan("A", 1, group(REEL, 1, 1)), log));

            // reel-1 has two plays, both in the set; reel-2 has one.
            assertThat(ids(recommendation.session())).containsExactly("reel-2");
        }

        @Test
        void aSetPickedTonightCountsItsTunesForTheRestOfTheSession() {
            Recommendation recommendation = recommender.recommend(request(repertoire,
                    plan("A", 1, new Block(new ItemKind.NamedFixedSet("medley-2"), 1), group(REEL, 1, 1)),
                    PracticeLog.EMPTY));

            assertThat(ids(recommendation.session())).containsExactly("reel-1", "reel-2");
        }

        @Test
        void aPausedNamedSetIsLeftOutAndSaysSo() {
            Repertoire paused = new Repertoire(tunes(REEL, 1), List.of(), List.of(
                    new FixedSet("medley", "The Medley", List.of("reel-1"), false)));

            Recommendation recommendation = recommender.recommend(request(
                    paused, plan("A", 1, new Block(new ItemKind.NamedFixedSet("medley"), 1)), PracticeLog.EMPTY));

            assertThat(recommendation.session().items()).isEmpty();
            assertThat(recommendation.session().notices()).containsExactly("The fixed set The Medley is paused, so it was left out.");
        }
    }

    @Nested
    class SessionPlans {

        @Test
        void aCombinationFollowsItsFormatSlotBySlot() {
            Recommendation recommendation = recommender.recommend(request(MSR_TUNES, plan("A", 1, msrs(1)), PracticeLog.EMPTY));

            assertThat(recommendation.session().items().getFirst().tunes())
                    .extracting(Tune::type).containsExactly(MARCH_2_4, STRATHSPEY, REEL);
        }

        @Test
        void aBlockThatCannotBeFilledIsLeftOutWithAPlainNotice() {
            Repertoire noReels = repertoire(tunes(MARCH_2_4, 1), tunes(STRATHSPEY, 1));

            Recommendation recommendation = recommender.recommend(request(noReels, plan("A", 1, msrs(2)), PracticeLog.EMPTY));

            assertThat(recommendation.session().items()).isEmpty();
            assertThat(recommendation.session().notices()).containsExactly("No reels in rotation, so the MSR was left out.");
        }

        @Test
        void usesTheNextPlanInTheRotationUnlessThePiperPicksOne() {
            SessionPlan a = plan("A", 1, msrs(1));
            SessionPlan b = plan("B", 2, group(REEL, 1, 1));
            PracticeLog log = log(session(TODAY.minusDays(1), "A"));

            Recommendation next = recommender.recommend(RecommendationRequest.usual(MSR_TUNES, List.of(a, b), usual(60), log, TODAY));
            Recommendation picked = recommender.recommend(new RecommendationRequest(
                    MSR_TUNES, List.of(a, b), usual(60), log, TODAY, Duration.ofMinutes(60), Optional.of("A")));

            assertThat(next.plan()).isEqualTo(b);
            assertThat(picked.plan()).isEqualTo(a);
        }
    }

    @Nested
    class FittingTheTime {

        // A set of three 3/4 marches is 3:30, an MSR 3:45, a piobaireachd 12:00.
        private final Repertoire repertoire = repertoire(
                tunes(MARCH_3_4, 3), tunes(MARCH_2_4, 2), tunes(STRATHSPEY, 2), tunes(REEL, 2), tunes(PIOBAIREACHD, 1));
        private final SessionPlan plan = plan("A", 1, group(MARCH_3_4, 3, 2), msrs(2), group(PIOBAIREACHD, 1, 1));

        @Test
        void suggestsDroppingWholeItemsWhenThePlanIsLongerThanTonight() {
            Recommendation recommendation = recommender.recommend(
                    request(repertoire, List.of(plan), usual(45), PracticeLog.EMPTY, Duration.ofMinutes(20)));

            assertThat(recommendation.session().total()).isEqualTo(Duration.parse("PT26M30S"));
            LengthSuggestion suggestion = recommendation.lengthSuggestion().orElseThrow();
            assertThat(suggestion.changes()).containsExactly(
                    new LengthSuggestion.Change(0, plan.blocks().get(0), 1),
                    new LengthSuggestion.Change(1, plan.blocks().get(1), 1));
            assertThat(suggestion.session().total()).isEqualTo(Duration.parse("PT19M15S"));
            assertThat(suggestion.session().items()).extracting(item -> item.tunes().size()).containsExactly(3, 3, 1);
        }

        @Test
        void suggestsAddingWholeItemsOnlyWhenTonightIsLongerThanUsual() {
            SessionPlan short_ = plan("A", 1, msrs(1), group(PIOBAIREACHD, 1, 1));

            Recommendation usualNight = recommender.recommend(
                    request(repertoire, List.of(short_), usual(30), PracticeLog.EMPTY, Duration.ofMinutes(30)));
            Recommendation longNight = recommender.recommend(
                    request(repertoire, List.of(short_), usual(20), PracticeLog.EMPTY, Duration.ofMinutes(30)));

            assertThat(usualNight.lengthSuggestion()).isEmpty();
            LengthSuggestion suggestion = longNight.lengthSuggestion().orElseThrow();
            assertThat(suggestion.changes()).containsExactly(new LengthSuggestion.Change(0, short_.blocks().get(0), 4));
            assertThat(suggestion.session().total()).isEqualTo(Duration.ofMinutes(27));
        }

        @Test
        void namesAnItemLongerThanTheWholeSessionRatherThanDroppingItSilently() {
            Tune long_ = Tune.of("piob-long", "A long piobaireachd", PIOBAIREACHD, PiobaireachdLength.LONG.length());
            Recommendation recommendation = recommender.recommend(request(Repertoire.ofTunes(List.of(long_)),
                    List.of(plan("A", 1, group(PIOBAIREACHD, 1, 1))), usual(15), PracticeLog.EMPTY, Duration.ofMinutes(15)));

            assertThat(recommendation.longerThanSession()).singleElement()
                    .satisfies(item -> assertThat(item.tunes()).containsExactly(long_));
            assertThat(recommendation.sessionIfAccepted().items()).isEmpty();
        }
    }

    @Nested
    class TargetDate {

        private final Settings fiveDaysToGo = new Settings(Duration.ofMinutes(30), Optional.of(TODAY.plusDays(5)));

        @Test
        void aTuneNotYetPlayedInTheFinalFortnightComesToTheFrontOfItsType() {
            PracticeLog log = log(
                    session(TODAY.minusDays(25), null, played("reel-1")),
                    session(TODAY.minusDays(20), null, played("reel-1")),
                    session(TODAY.minusDays(10), null, played("reel-1")),
                    session(TODAY.minusDays(2), null, played("reel-2")));
            Repertoire reels = repertoire(tunes(REEL, 2));
            List<SessionPlan> plans = List.of(plan("A", 1, group(REEL, 1, 1)));

            Recommendation withoutDate = recommender.recommend(RecommendationRequest.usual(reels, plans, usual(30), log, TODAY));
            Recommendation withDate = recommender.recommend(RecommendationRequest.usual(reels, plans, fiveDaysToGo, log, TODAY));

            assertThat(ids(withoutDate.session())).containsExactly("reel-2");
            assertThat(ids(withDate.session())).containsExactly("reel-1");
            assertThat(withoutDate.dateReport()).isEmpty();
        }

        @Test
        void offersAnItemForWhatStillNeedsAPlayWhenItsKindIsNotInTonightsSession() {
            Repertoire repertoire = new Repertoire(
                    List.of(tunes(MARCH_2_4, 1), tunes(STRATHSPEY, 1), tunes(REEL, 1), tunes(PIOBAIREACHD, 1))
                            .stream().flatMap(List::stream).toList(),
                    List.of(),
                    List.of(FixedSet.of("medley", "Medley", List.of("reel-1"))));

            Recommendation recommendation = recommender.recommend(RecommendationRequest.usual(
                    repertoire, List.of(plan("A", 1, msrs(1))), fiveDaysToGo, PracticeLog.EMPTY, TODAY));

            DateReport report = recommendation.dateReport().orElseThrow();
            assertThat(report.daysLeft()).isEqualTo(5);
            assertThat(report.offeredAdditions()).containsExactly(
                    new PracticeItem.Group(PIOBAIREACHD, repertoire.inRotation(PIOBAIREACHD)),
                    new PracticeItem.FixedSetItem(repertoire.fixedSet("medley").orElseThrow(), tunes(REEL, 1)));
            assertThat(report.allCovered()).isTrue();
            assertThat(report.fitsInTimeLeft()).isTrue();
        }

        @Test
        void reportsForThePlanAsPlannedTooForAPiperWhoDeclinesALongerNight() {
            Repertoire reels = repertoire(tunes(REEL, 3, Duration.ofMinutes(1)));
            List<SessionPlan> plans = List.of(plan("A", 1, group(REEL, 1, 1)));
            Settings oneMinuteUsually = new Settings(Duration.ofMinutes(1), Optional.of(TODAY.plusDays(5)));

            Recommendation longer = recommender.recommend(
                    request(reels, plans, oneMinuteUsually, PracticeLog.EMPTY, Duration.ofMinutes(3)));
            Recommendation usualNight = recommender.recommend(
                    request(reels, plans, oneMinuteUsually, PracticeLog.EMPTY, Duration.ofMinutes(1)));

            // Taking the longer night plays every reel; declining it leaves two for later.
            assertThat(longer.lengthSuggestion()).isPresent();
            assertThat(longer.dateReport().orElseThrow().tunesStillToPlay()).isEmpty();
            assertThat(longer.dateReportAsPlanned().orElseThrow().tunesStillToPlay())
                    .extracting(Tune::id).containsExactly("reel-2", "reel-3");
            // With nothing to suggest, the two are the same.
            assertThat(usualNight.lengthSuggestion()).isEmpty();
            assertThat(usualNight.dateReportAsPlanned()).isEqualTo(usualNight.dateReport());
        }

        @Test
        void onTheDayItselfSaysWhatWontMakeIt() {
            Settings today = new Settings(Duration.ofMinutes(30), Optional.of(TODAY));

            Recommendation recommendation = recommender.recommend(RecommendationRequest.usual(
                    repertoire(tunes(REEL, 2)), List.of(plan("A", 1, group(REEL, 1, 1))), today, PracticeLog.EMPTY, TODAY));

            DateReport report = recommendation.dateReport().orElseThrow();
            assertThat(report.daysLeft()).isZero();
            assertThat(report.tunesStillToPlay()).extracting(Tune::id).containsExactly("reel-2");
            assertThat(report.fitsInTimeLeft()).isFalse();
        }
    }
}
