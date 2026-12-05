package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.group;
import static io.github.connor2110.pipepractice.engine.Fixtures.msrs;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.repertoire;
import static io.github.connor2110.pipepractice.engine.Fixtures.request;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static io.github.connor2110.pipepractice.engine.Fixtures.usual;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_2_4;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_3_4;
import static io.github.connor2110.pipepractice.engine.model.TuneType.REEL;
import static io.github.connor2110.pipepractice.engine.model.TuneType.STRATHSPEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Timed blocks such as a warm-up (Connor, 5 Dec 2026). All names are made up. */
class TimedBlocksTest {

    private final Recommender recommender = new Recommender();
    private final Repertoire repertoire = repertoire(
            tunes(MARCH_2_4, 2), tunes(STRATHSPEY, 2), tunes(REEL, 2), tunes(MARCH_3_4, 3, Duration.ofMinutes(1)));

    private static Block warmUp(int minutes) {
        return new Block(new ItemKind.Timed("Warm-up", Duration.ofMinutes(minutes)), 1);
    }

    @Test
    void aTimedBlockTakesItsTimeInTheSessionWithNoTunes() {
        SessionPlan plan = plan("A", 1, warmUp(5), group(MARCH_3_4, 1, 1));

        Recommendation recommendation = recommender.recommend(
                request(repertoire, List.of(plan), usual(30), PracticeLog.EMPTY, Duration.ofMinutes(30)));

        PracticeItem first = recommendation.session().items().getFirst();
        assertThat(first).isEqualTo(new PracticeItem.Timed("Warm-up", Duration.ofMinutes(5)));
        assertThat(first.tunes()).isEmpty();
        assertThat(recommendation.session().total()).isEqualTo(Duration.ofMinutes(6));
    }

    @Test
    void onAShortNightTheOtherItemsGoFirstThenTheWarmUpThenTheLastMsr() {
        // 5:00 warm-up, two 1:00 3/4 marches, one MSR (2/4 110s + strathspey 65s + reel 50s = 3:45).
        SessionPlan plan = plan("A", 1, warmUp(5), group(MARCH_3_4, 1, 2), msrs(1));

        Recommendation nineMinutes = recommender.recommend(
                request(repertoire, List.of(plan), usual(30), PracticeLog.EMPTY, Duration.ofMinutes(9)));
        Recommendation fourMinutes = recommender.recommend(
                request(repertoire, List.of(plan), usual(30), PracticeLog.EMPTY, Duration.ofMinutes(4)));

        // 9:00: the two 3/4s go (11:45 to 8:45), the warm-up stays.
        assertThat(nineMinutes.lengthSuggestion().orElseThrow().session().items())
                .extracting(PracticeItem::kind).containsExactly(warmUp(5).kind(), new ItemKind.OfFormat("msr"));
        // 4:00: the warm-up goes too, before the last MSR.
        assertThat(fourMinutes.lengthSuggestion().orElseThrow().session().items())
                .extracting(PracticeItem::kind).containsExactly(new ItemKind.OfFormat("msr"));
    }

    @Test
    void aLongerNightNeverAddsAnotherWarmUp() {
        SessionPlan plan = plan("A", 1, warmUp(5), group(MARCH_3_4, 1, 1));

        Recommendation recommendation = recommender.recommend(
                request(repertoire, List.of(plan), usual(10), PracticeLog.EMPTY, Duration.ofMinutes(20)));

        assertThat(recommendation.sessionIfAccepted().items())
                .filteredOn(item -> item instanceof PracticeItem.Timed).hasSize(1);
        assertThat(recommendation.sessionIfAccepted().items()).hasSizeGreaterThan(2);
    }

    @Test
    void aTimedBlockNeedsANameUpTo40CharactersAndAtMostAnHour() {
        assertThat(new ItemKind.Timed("  Technique  ", Duration.ofMinutes(10)).label()).isEqualTo("Technique");
        assertThatIllegalArgumentException().isThrownBy(() -> new ItemKind.Timed(" ", Duration.ofMinutes(5)));
        assertThatIllegalArgumentException().isThrownBy(() -> new ItemKind.Timed("x".repeat(41), Duration.ofMinutes(5)));
        assertThatIllegalArgumentException().isThrownBy(() -> new ItemKind.Timed("Warm-up", Duration.ofMinutes(61)));
        assertThatIllegalArgumentException().isThrownBy(() -> new ItemKind.Timed("Warm-up", Duration.ZERO));
    }
}
