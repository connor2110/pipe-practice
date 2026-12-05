package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The usual length of each tune type, and of a short, medium and long piobaireachd: the piper's
 * own where they set one, otherwise the engine's default. A new tune starts with it; existing
 * tunes keep their own lengths.
 */
@Service
public class UsualLengths {

    /** An hour: longer than any tune, so a usual length beyond it is a typo. */
    public static final int MAX_SECONDS = 3600;

    private final UsualLengthRepository lengths;
    private final PiobaireachdLengthRepository piobaireachdLengths;

    UsualLengths(UsualLengthRepository lengths, PiobaireachdLengthRepository piobaireachdLengths) {
        this.lengths = lengths;
        this.piobaireachdLengths = piobaireachdLengths;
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

    /** A short, medium or long piobaireachd, in seconds. */
    @Transactional(readOnly = true)
    public int ofSize(PiobaireachdLength size) {
        return piobaireachd().get(size);
    }

    /** Short, medium and long, in seconds. */
    @Transactional(readOnly = true)
    public Map<PiobaireachdLength, Integer> piobaireachd() {
        Map<PiobaireachdLength, Integer> all = new EnumMap<>(PiobaireachdLength.class);
        Arrays.stream(PiobaireachdLength.values()).forEach(size -> all.put(size, (int) size.length().toSeconds()));
        piobaireachdLengths.findAll().forEach(own -> all.put(own.getSize(), own.getLengthSeconds()));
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
            requireUsable(seconds, "a " + type.displayName());
            boolean isDefault = type.defaultLength().map(length -> length.toSeconds() == seconds).orElse(false);
            if (!isDefault) {
                lengths.save(new UsualLengthEntity(type, seconds));
            }
        });
    }

    /**
     * Replaces the piper's own short, medium and long. A size given its engine default, or left
     * out, goes back to the default. Short, medium and long must stay in that order.
     */
    @Transactional
    public void replacePiobaireachd(Map<PiobaireachdLength, Integer> given) {
        Map<PiobaireachdLength, Integer> resulting = new EnumMap<>(PiobaireachdLength.class);
        Arrays.stream(PiobaireachdLength.values()).forEach(size -> resulting.put(size, (int) size.length().toSeconds()));
        given.forEach((size, seconds) -> {
            requireUsable(seconds, "a " + size.name().toLowerCase(Locale.ROOT) + " piobaireachd");
            resulting.put(size, seconds);
        });
        if (resulting.get(PiobaireachdLength.SHORT) >= resulting.get(PiobaireachdLength.MEDIUM)
                || resulting.get(PiobaireachdLength.MEDIUM) >= resulting.get(PiobaireachdLength.LONG)) {
            throw new IllegalArgumentException("A short piobaireachd must be shorter than a medium one, and a medium one shorter than a long one");
        }
        piobaireachdLengths.deleteAllInBatch();
        resulting.forEach((size, seconds) -> {
            if (size.length().toSeconds() != seconds) {
                piobaireachdLengths.save(new PiobaireachdLengthEntity(size, seconds));
            }
        });
    }

    /** Above zero and at most {@link #MAX_SECONDS}: anything longer is a typo. */
    private static void requireUsable(Integer seconds, String what) {
        if (seconds == null || seconds <= 0 || seconds > MAX_SECONDS) {
            throw new IllegalArgumentException("The usual length of " + what + " must be above zero and at most an hour");
        }
    }
}
