package io.github.connor2110.pipepractice.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntPredicate;

/**
 * The order PLAN.md describes (provisional, to be tried in the command line).
 *
 * <ul>
 *   <li>Dropping: take a block with two or more down by one; only when no block has two or more,
 *       drop a block entirely. Always the last such block first, so the start of the session
 *       stays as planned. Repeat until the session fits.
 *   <li>Adding: the mirror image. One more of each block, in plan order, first block first,
 *       skipping any block whose item doesn't fit. Repeat until nothing fits.
 * </ul>
 */
public final class ReduceThenDropFitter implements LengthFitter {

    @Override
    public List<Integer> shrink(List<Integer> counts, Function<List<Integer>, Session> build, Duration length) {
        List<Integer> current = new ArrayList<>(counts);
        while (build.apply(current).total().compareTo(length) > 0) {
            int block = lastIndexWhere(current, count -> count >= 2);
            if (block < 0) {
                block = lastIndexWhere(current, count -> count >= 1);
            }
            if (block < 0) {
                break; // Nothing left to drop.
            }
            current.set(block, current.get(block) - 1);
        }
        return List.copyOf(current);
    }

    @Override
    public List<Integer> grow(List<Integer> counts, Function<List<Integer>, Session> build, Duration length) {
        List<Integer> current = new ArrayList<>(counts);
        Session session = build.apply(current);
        boolean added = true;
        while (added) {
            added = false;
            for (int block = 0; block < current.size(); block++) {
                List<Integer> trial = new ArrayList<>(current);
                trial.set(block, trial.get(block) + 1);
                Session longer = build.apply(trial);
                // An item was really added (the block could be filled), and it still fits.
                boolean fits = longer.items().size() > session.items().size()
                        && longer.total().compareTo(length) <= 0;
                if (fits) {
                    current = trial;
                    session = longer;
                    added = true;
                }
            }
        }
        return List.copyOf(current);
    }

    private static int lastIndexWhere(List<Integer> counts, IntPredicate test) {
        for (int i = counts.size() - 1; i >= 0; i--) {
            if (test.test(counts.get(i))) {
                return i;
            }
        }
        return -1;
    }
}
