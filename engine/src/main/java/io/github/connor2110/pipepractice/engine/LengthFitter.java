package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.Block;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Decides which whole items to suggest dropping or adding when tonight's length differs from what
 * the session plan needs. It works only on how many items each block has, so an item is never
 * shortened. {@link ProtectedKindsFitter} is the order Connor decided (PLAN.md section 5, rule 4);
 * another order is another class.
 */
public interface LengthFitter {

    /** Block counts that bring the session within the length. */
    List<Integer> shrink(Fitting fitting);

    /** Block counts with whole items added for as long as they still fit within the length. */
    List<Integer> grow(Fitting fitting);

    /**
     * What a fitter works with.
     *
     * @param blocks tonight's plan's blocks; their counts are where fitting starts
     * @param build fills the blocks for a list of counts: the items of each block, in block order
     *     (a block nothing in rotation can fill has none)
     * @param need how much an item's tunes need a play: higher needs it more
     * @param length tonight's length
     * @param rest the rest between every two items, which counts towards the length
     */
    record Fitting(
            List<Block> blocks,
            Function<List<Integer>, List<List<PracticeItem>>> build,
            ToIntFunction<PracticeItem> need,
            Duration length,
            Duration rest) {

        public Fitting {
            blocks = List.copyOf(blocks);
            Objects.requireNonNull(rest, "Use Duration.ZERO for no rests");
        }

        /** A fitting with no rests between items. */
        public Fitting(List<Block> blocks, Function<List<Integer>, List<List<PracticeItem>>> build,
                ToIntFunction<PracticeItem> need, Duration length) {
            this(blocks, build, need, length, Duration.ZERO);
        }

        public List<Integer> plannedCounts() {
            return blocks.stream().map(Block::count).toList();
        }

        /** How long these items take, with a rest between every two of them. */
        public Duration total(List<List<PracticeItem>> itemsByBlock) {
            List<PracticeItem> items = itemsByBlock.stream().flatMap(List::stream).toList();
            return items.stream().map(PracticeItem::length).reduce(Session.rests(items.size(), rest), Duration::plus);
        }
    }
}
