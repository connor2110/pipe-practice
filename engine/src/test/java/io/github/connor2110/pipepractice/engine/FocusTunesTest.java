package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.group;
import static io.github.connor2110.pipepractice.engine.Fixtures.ids;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.played;
import static io.github.connor2110.pipepractice.engine.Fixtures.repertoire;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static io.github.connor2110.pipepractice.engine.Fixtures.usual;
import static io.github.connor2110.pipepractice.engine.model.TuneType.REEL;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Focus tunes (PLAN.md; Connor, 5 Dec 2026): about twice as often as the rest of their type. */
class FocusTunesTest {

    private final Recommender recommender = new Recommender();

    /** Plays each tune got over {@code nights} nights of one reel a night, each night logged. */
    private Map<String, Integer> playsOver(Repertoire repertoire, int nights) {
        SessionPlan oneReel = plan("A", 1, group(REEL, 1, 1));
        PracticeLog log = PracticeLog.EMPTY;
        Map<String, Integer> plays = new HashMap<>();
        // Nights within one 4-week window, so every play counts towards the balance.
        LocalDate first = TODAY.minusDays(nights);
        for (int night = 0; night < nights; night++) {
            LocalDate date = first.plusDays(night);
            Recommendation tonight = recommender.recommend(
                    RecommendationRequest.usual(repertoire, List.of(oneReel), usual(60), log, date));
            List<String> picked = ids(tonight.session());
            picked.forEach(id -> plays.merge(id, 1, Integer::sum));
            log = log.append(session(date, "A", played(picked.toArray(String[]::new))));
        }
        return plays;
    }

    @Test
    void aFocusTuneComesUpTwiceAsOftenAsTheRestOfItsType() {
        List<Tune> reels = new ArrayList<>(tunes(REEL, 3));
        reels.set(0, reels.get(0).focused());

        Map<String, Integer> plays = playsOver(repertoire(reels), 24);

        // 24 nights, shares 2:1:1.
        assertThat(plays).containsEntry("reel-1", 12).containsEntry("reel-2", 6).containsEntry("reel-3", 6);
    }

    @Test
    void withoutAFocusTuneTheShareIsEven() {
        assertThat(playsOver(repertoire(tunes(REEL, 3)), 24))
                .containsEntry("reel-1", 8).containsEntry("reel-2", 8).containsEntry("reel-3", 8);
    }

    @Test
    void theRestAreBehindOnlyAgainstTheFocusTunesDoubleShare() {
        List<Tune> reels = new ArrayList<>(tunes(REEL, 2));
        reels.set(0, reels.get(0).focused());
        Repertoire repertoire = repertoire(reels);

        // Four plays of the focus tune to the other's two: even, by their shares.
        PracticeLog even = Fixtures.log(
                session(TODAY.minusDays(6), null, played("reel-1")), session(TODAY.minusDays(5), null, played("reel-1")),
                session(TODAY.minusDays(4), null, played("reel-1")), session(TODAY.minusDays(3), null, played("reel-1")),
                session(TODAY.minusDays(2), null, played("reel-2")), session(TODAY.minusDays(1), null, played("reel-2")));
        // Four to none: the other is two plays short of its share, so "Behind".
        PracticeLog uneven = Fixtures.log(
                session(TODAY.minusDays(4), null, played("reel-1")), session(TODAY.minusDays(3), null, played("reel-1")),
                session(TODAY.minusDays(2), null, played("reel-1")), session(TODAY.minusDays(1), null, played("reel-1")));

        assertThat(Progress.of(repertoire, even, TODAY).tunes()).noneMatch(Progress.TuneProgress::behind);
        assertThat(Progress.of(repertoire, uneven, TODAY).tunes())
                .filteredOn(Progress.TuneProgress::behind).extracting(progress -> progress.tune().id())
                .containsExactly("reel-2");
    }
}
