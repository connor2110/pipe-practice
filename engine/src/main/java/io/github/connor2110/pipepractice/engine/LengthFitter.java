package io.github.connor2110.pipepractice.engine;

import java.time.Duration;
import java.util.List;
import java.util.function.Function;

/**
 * Decides which whole items to suggest dropping or adding when tonight's length differs from what
 * the session plan needs. It works only on how many items each block has, so an item is never
 * shortened.
 *
 * <p>The order is not settled yet (PLAN.md section 9), so it lives behind this interface: trying
 * another order means writing one class. {@link ReduceThenDropFitter} is the current one.
 */
public interface LengthFitter {

    /**
     * Block counts that bring the session within {@code length}.
     *
     * @param counts the plan's count for each block, in block order
     * @param build fills a session for a given list of counts, so the real total can be checked
     * @param length tonight's length
     */
    List<Integer> shrink(List<Integer> counts, Function<List<Integer>, Session> build, Duration length);

    /** Block counts with whole items added for as long as they still fit within {@code length}. */
    List<Integer> grow(List<Integer> counts, Function<List<Integer>, Session> build, Duration length);
}
