package io.github.connor2110.pipepractice.engine;

import java.time.Duration;
import java.util.List;

/**
 * A session with its tunes chosen.
 *
 * @param items the items, in playing order
 * @param notices plain-English notes on anything in the plan that couldn't be filled, such as
 *     "No reels in rotation, so the MSR was left out."
 */
public record Session(List<PracticeItem> items, List<String> notices) {

    public Session {
        items = List.copyOf(items);
        notices = List.copyOf(notices);
    }

    /** How long the whole session takes. */
    public Duration total() {
        return items.stream().map(PracticeItem::length).reduce(Duration.ZERO, Duration::plus);
    }
}
