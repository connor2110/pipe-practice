package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.Block;
import java.util.List;

/**
 * Whole items to drop or add so the session fits tonight's length. It is only a suggestion: the
 * piper confirms it or changes it.
 *
 * @param changes the blocks whose count changes
 * @param session the session with those changes made
 */
public record LengthSuggestion(List<Change> changes, Session session) {

    public LengthSuggestion {
        changes = List.copyOf(changes);
    }

    /**
     * One block of the plan going from its planned count to the suggested count.
     *
     * @param blockIndex the block's place in the plan (a plan can have two blocks alike)
     */
    public record Change(int blockIndex, Block block, int suggestedCount) {

        /** Positive for items added, negative for items dropped. */
        public int difference() {
            return suggestedCount - block.count();
        }
    }
}
