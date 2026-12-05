package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.group;
import static io.github.connor2110.pipepractice.engine.Fixtures.ids;
import static io.github.connor2110.pipepractice.engine.Fixtures.msrs;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.repertoire;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static io.github.connor2110.pipepractice.engine.Fixtures.usual;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_2_4;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_6_8;
import static io.github.connor2110.pipepractice.engine.model.TuneType.REEL;
import static io.github.connor2110.pipepractice.engine.model.TuneType.STRATHSPEY;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Tune keys (Connor, 5 Dec 2026): two 6/8 marches, one in A and one in D. Names are made up. */
class TuneKeysTest {

    private final Recommender recommender = new Recommender();

    private List<String> twoSixEights(Repertoire repertoire, PracticeLog log) {
        return ids(recommender.recommend(RecommendationRequest.usual(
                repertoire, List.of(plan("A", 1, group(MARCH_6_8, 2, 1))), usual(60), log, TODAY)).session());
    }

    @Test
    void amongTunesEquallyBehindAnItemTakesADifferentKey() {
        List<Tune> marches = tunes(MARCH_6_8, 3);
        // 1 and 2 in A, 3 in D: without keys the item would be 1 and 2.
        Repertoire keyed = repertoire(List.of(marches.get(0).inKey(TuneKey.A), marches.get(1).inKey(TuneKey.A),
                marches.get(2).inKey(TuneKey.D)));

        assertThat(twoSixEights(repertoire(marches), PracticeLog.EMPTY)).containsExactly("march-6-8-1", "march-6-8-2");
        assertThat(twoSixEights(keyed, PracticeLog.EMPTY)).containsExactly("march-6-8-1", "march-6-8-3");
    }

    @Test
    void balanceStillComesFirst() {
        List<Tune> marches = tunes(MARCH_6_8, 3);
        Repertoire keyed = repertoire(List.of(marches.get(0).inKey(TuneKey.A), marches.get(1).inKey(TuneKey.A),
                marches.get(2).inKey(TuneKey.D)));
        // The one in D was played last night, so it's behind neither: the two in A are the item.
        PracticeLog log = Fixtures.log(session(TODAY.minusDays(1), null, played("march-6-8-3")));

        assertThat(twoSixEights(keyed, log)).containsExactly("march-6-8-1", "march-6-8-2");
    }

    @Test
    void aTuneWithNoKeyNeverClashes() {
        List<Tune> marches = tunes(MARCH_6_8, 3);
        Repertoire keyed = repertoire(List.of(marches.get(0).inKey(TuneKey.A), marches.get(1),
                marches.get(2).inKey(TuneKey.D)));

        assertThat(twoSixEights(keyed, PracticeLog.EMPTY)).containsExactly("march-6-8-1", "march-6-8-2");
    }

    @Test
    void onlyTunesOfTheSameTypeCountAsClashing() {
        // An MSR: the march is in A, and so is the first reel. Different types never clash, so
        // the first reel still comes, as it would without keys.
        Repertoire msr = repertoire(
                List.of(tunes(MARCH_2_4, 1).get(0).inKey(TuneKey.A)), tunes(STRATHSPEY, 1),
                List.of(tunes(REEL, 2).get(0).inKey(TuneKey.A), tunes(REEL, 2).get(1).inKey(TuneKey.D)));

        assertThat(ids(recommender.recommend(RecommendationRequest.usual(
                msr, List.of(plan("A", 1, msrs(1))), usual(60), PracticeLog.EMPTY, TODAY)).session()))
                .containsExactly("march-2-4-1", "strathspey-1", "reel-1");
    }
}
