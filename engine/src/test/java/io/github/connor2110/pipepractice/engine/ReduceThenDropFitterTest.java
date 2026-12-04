package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** The order for dropping and adding, tested with a stand-in session of fixed item lengths. */
class ReduceThenDropFitterTest {

    private final ReduceThenDropFitter fitter = new ReduceThenDropFitter();

    /** Builds a session where an item of block i takes {@code minutes[i]} minutes. */
    private static Function<List<Integer>, Session> itemsOf(int... minutes) {
        return counts -> {
            List<PracticeItem> items = new ArrayList<>();
            for (int block = 0; block < counts.size(); block++) {
                Tune tune = tunes(TuneType.REEL, 1, Duration.ofMinutes(minutes[block])).getFirst();
                items.addAll(Collections.nCopies(counts.get(block), new PracticeItem.Group(TuneType.REEL, List.of(tune))));
            }
            return new Session(items, List.of());
        };
    }

    @Test
    void takesBlocksOfTwoOrMoreDownByOneBeforeDroppingABlock() {
        // Two sets of 3/4s (4 min each), two MSRs (4 min each), one piobaireachd (12 min): 28 minutes.
        var build = itemsOf(4, 4, 12);

        assertThat(fitter.shrink(List.of(2, 2, 1), build, Duration.ofMinutes(24))).containsExactly(2, 1, 1);
        assertThat(fitter.shrink(List.of(2, 2, 1), build, Duration.ofMinutes(20))).containsExactly(1, 1, 1);
        // No block has two any more, so the last block goes: the piobaireachd.
        assertThat(fitter.shrink(List.of(2, 2, 1), build, Duration.ofMinutes(15))).containsExactly(1, 1, 0);
    }

    @Test
    void leavesThePlanAloneWhenItFits() {
        assertThat(fitter.shrink(List.of(2, 1), itemsOf(5, 5), Duration.ofMinutes(15))).containsExactly(2, 1);
    }

    @Test
    void dropsEverythingIfNothingFits() {
        assertThat(fitter.shrink(List.of(1, 1), itemsOf(20, 20), Duration.ofMinutes(10))).containsExactly(0, 0);
    }

    @Test
    void addsOneMoreOfEachBlockInPlanOrderUntilNothingFits() {
        // 5 + 12 = 17 minutes planned, 40 available: +5, +12 (34), +5 (39), then nothing fits.
        assertThat(fitter.grow(List.of(1, 1), itemsOf(5, 12), Duration.ofMinutes(40))).containsExactly(3, 2);
    }

    @Test
    void skipsABlockWhoseItemDoesNotFitButKeepsAddingOthers() {
        // 5 + 12 = 17 planned, 30 available: the 12-minute block never fits again.
        assertThat(fitter.grow(List.of(1, 1), itemsOf(5, 12), Duration.ofMinutes(30))).containsExactly(3, 1);
    }

    @Test
    void addsNothingForABlockThatCannotBeFilled() {
        Function<List<Integer>, Session> nothingToPlay = counts -> new Session(List.of(), List.of());

        assertThat(fitter.grow(List.of(1), nothingToPlay, Duration.ofMinutes(30))).containsExactly(1);
    }
}
