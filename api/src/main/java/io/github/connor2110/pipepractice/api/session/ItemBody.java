package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.engine.PracticeItem;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.List;

/**
 * An item of a session as the API shows it, and as the app sends tonight's items back for "fill in"
 * and "suggest a replacement".
 *
 * @param kind FORMAT (a combination), TYPE (tunes of one type), FIXED_SET, or TIMED (a warm-up or the
 *     like: no tunes, its name and length are its label and minutes, and it isn't logged)
 * @param format for FORMAT: the format's id ("msr", or an own format's number)
 * @param type for TYPE: the tune type
 * @param fixedSetId for FIXED_SET: the set
 * @param name what the item is called ("MSR", "Practice Medley"); ignored when sent, but for TIMED
 * @param tunes the tunes in playing order; only their ids are read when sent. None for TIMED.
 * @param lengthSeconds the total of its tunes; ignored when sent, but for TIMED
 */
public record ItemBody(@NotNull Kind kind, String format, TuneType type, Long fixedSetId, String name,
        @NotNull List<@NotNull TuneBody> tunes, Integer lengthSeconds) {

    public enum Kind { FORMAT, TYPE, FIXED_SET, TIMED }

    /** A tune of an item. */
    public record TuneBody(@NotNull Long id, String name, TuneType type, Integer lengthSeconds) {

        static TuneBody of(Tune tune) {
            return new TuneBody(Long.parseLong(tune.id()), tune.name(), tune.type(), (int) tune.length().toSeconds());
        }
    }

    static ItemBody of(PracticeItem item) {
        List<TuneBody> tunes = item.tunes().stream().map(TuneBody::of).toList();
        int length = (int) item.length().toSeconds();
        return switch (item) {
            case PracticeItem.Combination combination -> new ItemBody(Kind.FORMAT, combination.format().id(), null, null,
                    combination.format().name(), tunes, length);
            case PracticeItem.Group group -> new ItemBody(Kind.TYPE, null, group.type(), null,
                    groupName(group), tunes, length);
            case PracticeItem.FixedSetItem set -> new ItemBody(Kind.FIXED_SET, null, null,
                    Long.parseLong(set.fixedSet().id()), set.fixedSet().name(), tunes, length);
            case PracticeItem.Timed timed -> new ItemBody(Kind.TIMED, null, null, null, timed.label(), tunes, length);
        };
    }

    /** In sentence case: "Piobaireachd" for one tune, "3/4 marches" for a set. */
    static String groupName(PracticeItem.Group group) {
        String name = group.tunes().size() == 1 ? group.type().displayName() : group.type().pluralName();
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** The engine's item, its tunes and set looked up in the repertoire. */
    PracticeItem toEngine(Repertoire repertoire) {
        if (kind == Kind.TIMED) {
            if (!tunes.isEmpty() || name == null || lengthSeconds == null) {
                throw new IllegalArgumentException("A TIMED item has a name and lengthSeconds, and no tunes");
            }
            return new PracticeItem.Timed(name, Duration.ofSeconds(lengthSeconds));
        }
        if (tunes.isEmpty()) {
            throw new IllegalArgumentException("A " + kind + " item needs its tunes");
        }
        List<Tune> found = tunes.stream()
                .map(tune -> repertoire.tune(String.valueOf(tune.id()))
                        .orElseThrow(() -> new IllegalArgumentException("No tune with id " + tune.id())))
                .toList();
        return switch (kind) {
            case FORMAT -> new PracticeItem.Combination(repertoire.format(String.valueOf(format))
                    .orElseThrow(() -> new IllegalArgumentException("No format with id " + format)), found);
            case TYPE -> {
                if (type == null) {
                    throw new IllegalArgumentException("A TYPE item needs its type");
                }
                yield new PracticeItem.Group(type, found);
            }
            case FIXED_SET -> new PracticeItem.FixedSetItem(repertoire.fixedSet(String.valueOf(fixedSetId))
                    .orElseThrow(() -> new IllegalArgumentException("No fixed set with id " + fixedSetId)), found);
            case TIMED -> throw new IllegalStateException("Handled above");
        };
    }
}
