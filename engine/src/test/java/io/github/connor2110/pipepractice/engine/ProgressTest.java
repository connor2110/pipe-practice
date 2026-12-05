package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.log;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.set;
import static io.github.connor2110.pipepractice.engine.Fixtures.tune;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProgressTest {

    private final List<Tune> reels = tunes(TuneType.REEL, 3);
    private final Repertoire repertoire = new Repertoire(
            List.of(reels.get(0), reels.get(1), reels.get(2).paused()),
            List.of(),
            List.of(FixedSet.of("medley-1", "Medley 1", List.of("reel-1")),
                    FixedSet.of("medley-2", "Medley 2", List.of("reel-2"))));

    @Test
    void showsPlaysLastPlayedAndWhichTunesAreBehind() {
        PracticeLog log = log(
                session(TODAY.minusDays(40), null, played("reel-3")),
                session(TODAY.minusDays(2), null, played("reel-1"), set("medley-1", tune("reel-1"))));

        Progress progress = Progress.of(repertoire, log, TODAY);

        assertThat(progress.tunes()).extracting(t -> t.tune().id(), Progress.TuneProgress::plays,
                        Progress.TuneProgress::behind)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("reel-1", 2, false),
                        org.assertj.core.groups.Tuple.tuple("reel-2", 0, true),
                        // Paused: never "behind", but its history is kept.
                        org.assertj.core.groups.Tuple.tuple("reel-3", 0, false));
        assertThat(progress.tunes().get(2).lastPlayed()).contains(TODAY.minusDays(40));
        // Medley 2 is one play short of medley 1: not enough for the tag, which needs two.
        assertThat(progress.fixedSets()).extracting(Progress.FixedSetProgress::plays, Progress.FixedSetProgress::behind)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, false), org.assertj.core.groups.Tuple.tuple(0, false));
        assertThat(progress.streaks()).isEqualTo(new Streaks(0, 1));
    }

    @Test
    void aFixedSetTwoPlaysShortIsBehind() {
        PracticeLog log = log(
                session(TODAY.minusDays(3), null, set("medley-1", tune("reel-1"))),
                session(TODAY.minusDays(2), null, set("medley-1", tune("reel-1"))));

        Progress progress = Progress.of(repertoire, log, TODAY);

        assertThat(progress.fixedSets()).extracting(Progress.FixedSetProgress::behind).containsExactly(false, true);
    }

    @Test
    void nothingIsBehindWhenAllAreLevel() {
        Progress progress = Progress.of(repertoire, PracticeLog.EMPTY, TODAY);

        List<Boolean> behind = new ArrayList<>();
        progress.tunes().forEach(t -> behind.add(t.behind()));
        progress.fixedSets().forEach(s -> behind.add(s.behind()));
        assertThat(behind).containsOnly(false);
    }
}
