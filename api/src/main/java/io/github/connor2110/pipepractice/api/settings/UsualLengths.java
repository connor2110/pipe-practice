package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The usual length of each tune type: the piper's own where they set one, otherwise the engine's
 * default. A new tune starts with it; existing tunes keep their own lengths.
 */
@Service
public class UsualLengths {

    /** An hour: longer than any tune, so a usual length beyond it is a typo. */
    public static final int MAX_SECONDS = 3600;

    private final UsualLengthRepository lengths;

    UsualLengths(UsualLengthRepository lengths) {
        this.lengths = lengths;
    }

    /** In seconds; empty for a piobaireachd, which is short, medium or long instead. */
    @Transactional(readOnly = true)
    public Optional<Integer> of(TuneType type) {
        return Optional.ofNullable(all().get(type));
    }

    /** Every type but the piobaireachd, in seconds. */
    @Transactional(readOnly = true)
    public Map<TuneType, Integer> all() {
        Map<TuneType, Integer> all = new EnumMap<>(TuneType.class);
        Arrays.stream(TuneType.values())
                .forEach(type -> type.defaultLength().ifPresent(length -> all.put(type, (int) length.toSeconds())));
        lengths.findAll().forEach(own -> all.put(own.getType(), own.getLengthSeconds()));
        return all;
    }

    /**
     * Replaces the piper's own lengths. A type given its engine default, or left out, goes back to
     * the default.
     */
    @Transactional
    public void replace(Map<TuneType, Integer> given) {
        if (given.containsKey(TuneType.PIOBAIREACHD)) {
            throw new IllegalArgumentException("A piobaireachd is short, medium or long: it has no usual length");
        }
        lengths.deleteAllInBatch();
        given.forEach((type, seconds) -> {
            if (seconds == null || seconds <= 0 || seconds > MAX_SECONDS) {
                throw new IllegalArgumentException("The usual length of a " + type.displayName()
                        + " must be above zero and at most an hour");
            }
            boolean isDefault = type.defaultLength().map(length -> length.toSeconds() == seconds).orElse(false);
            if (!isDefault) {
                lengths.save(new UsualLengthEntity(type, seconds));
            }
        });
    }
}
