package io.github.connor2110.pipepractice.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The drop and add order, on a stand-in session where each block's items have a fixed length and need. */
class ProtectedKindsFitterTest {

    private static final ItemKind MSR = new ItemKind.OfFormat(Format.MSR.id());
    private static final ItemKind PIOBAIREACHD = new ItemKind.OfType(TuneType.PIOBAIREACHD, 1);
    private static final ItemKind SET_OF_3_4S = new ItemKind.OfType(TuneType.MARCH_3_4, 3);
    private static final ItemKind SET_OF_6_8S = new ItemKind.OfType(TuneType.MARCH_6_8, 3);
    private static final ItemKind FIXED_SET = new ItemKind.AnyFixedSet();

    private final ProtectedKindsFitter fitter = new ProtectedKindsFitter();

    /** A block of `count` items, each `minutes` long with this need. */
    private record Spec(ItemKind kind, int count, int minutes, int need) {
    }

    private static LengthFitter.Fitting fitting(int lengthMinutes, Spec... specs) {
        List<Block> blocks = new ArrayList<>();
        for (Spec spec : specs) {
            blocks.add(new Block(spec.kind(), spec.count()));
        }
        return new LengthFitter.Fitting(blocks,
                counts -> {
                    List<List<PracticeItem>> byBlock = new ArrayList<>();
                    for (int block = 0; block < counts.size(); block++) {
                        List<PracticeItem> items = new ArrayList<>();
                        for (int n = 0; n < counts.get(block); n++) {
                            Tune tune = Tune.of(block + "-" + n, "Tune", TuneType.REEL,
                                    Duration.ofMinutes(specs[block].minutes()));
                            items.add(new PracticeItem.Group(TuneType.REEL, List.of(tune)));
                        }
                        byBlock.add(items);
                    }
                    return byBlock;
                },
                item -> specs[Integer.parseInt(item.tunes().getFirst().id().split("-")[0])].need(),
                Duration.ofMinutes(lengthMinutes));
    }

    private static LengthFitter.Fitting withRest(LengthFitter.Fitting fitting, int restMinutes) {
        return new LengthFitter.Fitting(fitting.blocks(), fitting.build(), fitting.need(), fitting.length(),
                Duration.ofMinutes(restMinutes));
    }

    @Test
    void restsCountTowardsTheTimeSoTheyCanMeanADrop() {
        // 3/4s 4 + MSR 4 + piobaireachd 12 = 20 minutes: it fits 24 minutes as it is, but with a
        // 3-minute rest after each of the first two items it takes 26, so the 3/4s go.
        var plan = fitting(24, new Spec(SET_OF_3_4S, 1, 4, 0), new Spec(MSR, 1, 4, 0), new Spec(PIOBAIREACHD, 1, 12, 0));

        assertThat(fitter.shrink(plan)).containsExactly(1, 1, 1);
        assertThat(fitter.shrink(withRest(plan, 3))).containsExactly(0, 1, 1);
    }

    @Test
    void anAddedItemBringsItsRestWithIt() {
        // An MSR of 4 minutes and a set of 6/8s of 2, on a 14-minute night. With no rests, a
        // second MSR and two more sets fill it exactly (8 + 6). With 2-minute rests each item
        // added costs 2 more: one more set (4 + 4, and 2 rests, makes 12), and nothing else fits.
        var plan = fitting(14, new Spec(MSR, 1, 4, 0), new Spec(SET_OF_6_8S, 1, 2, 1));

        assertThat(fitter.grow(plan)).containsExactly(2, 3);
        assertThat(fitter.grow(withRest(plan, 2))).containsExactly(1, 2);
    }

    @Test
    void dropsTheExtraMsrBeforeAnythingElse() {
        // 3/4s 4 + two MSRs 4 each + piobaireachd 12 = 24 minutes.
        var plan = fitting(20, new Spec(SET_OF_3_4S, 1, 4, 0), new Spec(MSR, 2, 4, 0), new Spec(PIOBAIREACHD, 1, 12, 0));

        assertThat(fitter.shrink(plan)).containsExactly(1, 1, 1);
    }

    @Test
    void thenTheWarmUpsAndOtherItems() {
        var plan = fitting(16, new Spec(SET_OF_3_4S, 1, 4, 0), new Spec(MSR, 2, 4, 0), new Spec(PIOBAIREACHD, 1, 12, 0));

        assertThat(fitter.shrink(plan)).containsExactly(0, 1, 1);
    }

    @Test
    void lastOfAllTheFinalProtectedItemsLeastNeedFirst() {
        // The MSR's tunes need a play more than the piobaireachd's, so the piobaireachd goes.
        var plan = fitting(10, new Spec(SET_OF_3_4S, 1, 4, 0), new Spec(MSR, 2, 4, 3), new Spec(PIOBAIREACHD, 1, 12, 1));

        assertThat(fitter.shrink(plan)).containsExactly(0, 1, 0);
    }

    @Test
    void withinAStepTheItemThatLeastNeedsAPlayGoesFirst() {
        var plan = fitting(10, new Spec(SET_OF_6_8S, 1, 5, 1), new Spec(SET_OF_3_4S, 1, 5, 4), new Spec(MSR, 1, 4, 0));

        assertThat(fitter.shrink(plan)).containsExactly(0, 1, 1);
    }

    @Test
    void onATieTheLaterItemGoes() {
        var plan = fitting(10, new Spec(SET_OF_6_8S, 1, 5, 2), new Spec(SET_OF_3_4S, 1, 5, 2), new Spec(MSR, 1, 4, 0));

        assertThat(fitter.shrink(plan)).containsExactly(1, 0, 1);
    }

    @Test
    void fixedSetsAreProtectedToo() {
        var plan = fitting(11, new Spec(FIXED_SET, 2, 4, 0), new Spec(SET_OF_3_4S, 1, 4, 0));

        assertThat(fitter.shrink(plan)).containsExactly(1, 1);
    }

    @Test
    void stopsAsSoonAsItFits() {
        var plan = fitting(30, new Spec(SET_OF_3_4S, 1, 4, 0), new Spec(MSR, 2, 4, 0), new Spec(PIOBAIREACHD, 1, 12, 0));

        assertThat(fitter.shrink(plan)).containsExactly(1, 2, 1);
    }

    @Test
    void addingGoesInRoundsOtherItemsFirstThenTheProtectedKinds() {
        // 8 planned, 20 available. Round 1: +3/4s (12), +MSR (16). Round 2: +3/4s (20). Then full.
        var plan = fitting(20, new Spec(MSR, 1, 4, 5), new Spec(SET_OF_3_4S, 1, 4, 0));
        assertThat(fitter.grow(plan)).containsExactly(2, 3);

        // 9 planned, 22 available. Round 1: +3/4s (13), then the protected kinds, most need first:
        // +MSR (17), +piobaireachd (18). Round 2: +3/4s (22). Then nothing fits.
        var tight = fitting(22, new Spec(MSR, 1, 4, 5), new Spec(SET_OF_3_4S, 1, 4, 0), new Spec(PIOBAIREACHD, 1, 1, 0));
        assertThat(fitter.grow(tight)).containsExactly(2, 3, 2);
    }

    @Test
    void addingTakesTheItemThatMostNeedsAPlayFirst() {
        var plan = fitting(14, new Spec(SET_OF_6_8S, 1, 3, 1), new Spec(SET_OF_3_4S, 1, 3, 2), new Spec(MSR, 1, 4, 0));

        // 10 planned, 4 spare: one more set, the 3/4s (need 2 beats 1).
        assertThat(fitter.grow(plan)).containsExactly(1, 2, 1);
    }

    @Test
    void addsNothingForABlockThatCannotBeFilled() {
        var empty = new LengthFitter.Fitting(List.of(new Block(SET_OF_3_4S, 1)),
                counts -> List.of(List.of()), item -> 0, Duration.ofMinutes(30));

        assertThat(fitter.grow(empty)).containsExactly(1);
    }
}
