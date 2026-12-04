package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.log;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.set;
import static io.github.connor2110.pipepractice.engine.Fixtures.skipped;
import static io.github.connor2110.pipepractice.engine.Fixtures.tune;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlayHistoryTest {

    @Test
    void countsPlaysInTheTwentyEightDaysUpToAndIncludingTheDate() {
        PlayHistory history = PlayHistory.of(log(
                session(TODAY.minusDays(28), null, played("reel-1")),
                session(TODAY.minusDays(27), null, played("reel-2")),
                session(TODAY, null, played("reel-3"))), TODAY);

        assertThat(history.tunePlays("reel-1")).isZero();
        assertThat(history.tunePlays("reel-2")).isEqualTo(1);
        assertThat(history.tunePlays("reel-3")).isEqualTo(1);
    }

    @Test
    void lastPlayedLooksBackOverTheWholeLog() {
        PlayHistory history = PlayHistory.of(log(session(TODAY.minusDays(100), null, played("reel-1"))), TODAY);

        assertThat(history.tunePlays("reel-1")).isZero();
        assertThat(history.tuneLastPlayed("reel-1")).contains(TODAY.minusDays(100));
        assertThat(history.tuneLastPlayed("reel-2")).isEmpty();
    }

    @Test
    void aPartialRunCountsOnlyTheTunesPlayedAndPairsOnlyThem() {
        PlayedItem partMsr = new PlayedItem.TunesPlayed(List.of(
                new PlayedTune("march-1", true),
                new PlayedTune("strathspey-1", true),
                new PlayedTune("reel-1", false)));
        PlayHistory history = PlayHistory.of(log(session(TODAY, null, partMsr)), TODAY);

        assertThat(history.tunePlays("march-1")).isEqualTo(1);
        assertThat(history.tunePlays("strathspey-1")).isEqualTo(1);
        assertThat(history.tunePlays("reel-1")).isZero();
        assertThat(history.pairings("march-1", "strathspey-1")).isEqualTo(1);
        assertThat(history.pairings("strathspey-1", "march-1")).isEqualTo(1);
        assertThat(history.pairings("march-1", "reel-1")).isZero();
    }

    @Test
    void aFixedSetIsAPlayOfTheSetOnlyWhenPlayedInFull() {
        PlayHistory history = PlayHistory.of(log(session(TODAY, null,
                set("medley", tune("air-1"), tune("jig-1")),
                set("band-msr", tune("march-1"), skipped("reel-1")))), TODAY);

        assertThat(history.fixedSetPlays("medley")).isEqualTo(1);
        assertThat(history.fixedSetPlays("band-msr")).isZero();
        assertThat(history.fixedSetLastPlayed("band-msr")).isEmpty();
    }

    @Test
    void eachTunePlayedInAFixedSetGetsAPlayButNoPairing() {
        PlayHistory history = PlayHistory.of(log(session(TODAY, null,
                set("band-msr", tune("march-1"), tune("strathspey-1"), skipped("reel-1")))), TODAY);

        assertThat(history.tunePlays("march-1")).isEqualTo(1);
        assertThat(history.tunePlays("strathspey-1")).isEqualTo(1);
        assertThat(history.tunePlays("reel-1")).isZero();
        assertThat(history.tuneLastPlayed("march-1")).contains(TODAY);
        assertThat(history.pairings("march-1", "strathspey-1")).isZero();
    }

    @Test
    void pairingsOutsideTheWindowAreForgotten() {
        PlayHistory history = PlayHistory.of(log(
                session(TODAY.minusDays(40), null, played("march-1", "strathspey-1"))), TODAY);

        assertThat(history.pairings("march-1", "strathspey-1")).isZero();
    }

    @Test
    void aTuneRepeatedInOneItemIsNotPairedWithItself() {
        PlayHistory history = PlayHistory.of(log(session(TODAY, null, played("air-1", "air-2", "air-1"))), TODAY);

        assertThat(history.tunePlays("air-1")).isEqualTo(2);
        assertThat(history.pairings("air-1", "air-1")).isZero();
        assertThat(history.pairings("air-1", "air-2")).isEqualTo(1);
    }

    @Test
    void playedSinceIncludesTheDayItself() {
        PlayHistory history = PlayHistory.of(log(session(TODAY.minusDays(5), null, played("reel-1"))), TODAY);

        assertThat(history.tunePlayedSince("reel-1", TODAY.minusDays(5))).isTrue();
        assertThat(history.tunePlayedSince("reel-1", TODAY.minusDays(4))).isFalse();
    }
}
