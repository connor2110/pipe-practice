package io.github.connor2110.pipepractice.engine.model;

import java.util.Objects;

/**
 * One block of a session plan: a kind of item and how many of them, such as "two MSRs". To fit a
 * shorter session the count can go down; the item itself is never cut.
 */
public record Block(ItemKind kind, int count) {

    public Block {
        Objects.requireNonNull(kind, "A block needs an item kind");
        if (count < 1) {
            throw new IllegalArgumentException("A block needs a count of at least one");
        }
    }
}
