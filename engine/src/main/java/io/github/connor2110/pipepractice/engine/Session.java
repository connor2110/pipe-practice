package io.github.connor2110.pipepractice.engine;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * A session with its tunes chosen.
 *
 * @param items the items, in playing order
 * @param notices plain-English notes on anything in the plan that couldn't be filled, such as
 *     "No reels in rotation, so the MSR was left out."
 * @param rest the rest between every two items; zero for none
 */
public record Session(List<PracticeItem> items, List<String> notices, Duration rest) {

    public Session {
        items = List.copyOf(items);
        notices = List.copyOf(notices);
        Objects.requireNonNull(rest, "Use Duration.ZERO for no rests");
    }

    /** A session with no rests between its items. */
    public Session(List<PracticeItem> items, List<String> notices) {
        this(items, notices, Duration.ZERO);
    }

    /** How long the whole session takes: its items, and a rest between every two of them. */
    public Duration total() {
        return items.stream().map(PracticeItem::length).reduce(rests(items.size(), rest), Duration::plus);
    }

    /** The rests among {@code items} items: one fewer than the items, none for one item or none. */
    static Duration rests(int items, Duration rest) {
        return rest.multipliedBy(Math.max(0, items - 1));
    }
}
