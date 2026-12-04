package io.github.connor2110.pipepractice.engine.model;

import java.util.List;

/**
 * The shape of a session, set up by the piper: an ordered list of blocks. The piper decides the mix
 * of types here; the engine only chooses which tunes fill each block.
 *
 * @param id a unique id, recorded in the log
 * @param name the piper's name for it
 * @param position its place in the rotation (plans are played A, B, C, A...)
 * @param blocks the blocks, in playing order
 */
public record SessionPlan(String id, String name, int position, List<Block> blocks) {

    public SessionPlan {
        Checks.requireText(id, "A session plan needs an id");
        Checks.requireText(name, "Session plan " + id + " needs a name");
        Checks.requireNotEmpty(blocks, "Session plan " + id + " needs at least one block");
        blocks = List.copyOf(blocks);
    }
}
