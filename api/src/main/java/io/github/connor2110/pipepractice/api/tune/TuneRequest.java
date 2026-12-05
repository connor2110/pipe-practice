package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * A tune to add or change.
 *
 * @param lengthSeconds the length, at most an hour; leave it out for the type's default
 * @param piobaireachdLength for a piobaireachd with no {@code lengthSeconds}: SHORT, MEDIUM or LONG
 * @param parts optional, and not for a piobaireachd; with no length either, the type's usual parts
 * @param notes optional
 * @param inRotation optional, default true
 * @param focus optional: a focus tune comes up about twice as often while Advanced is on. Left out,
 *     a new tune isn't one and a changed tune stays as it was.
 * @param key optional: the tune's key (A, D, B_MINOR or G), used while Advanced and Tune keys are on,
 *     or NONE to take it off. Left out, a new tune has none and a changed tune keeps its own.
 */
public record TuneRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull TuneType type,
        @Positive @Max(UsualLengths.MAX_SECONDS) Integer lengthSeconds,
        PiobaireachdLength piobaireachdLength,
        @Min(1) @Max(12) Integer parts,
        @Size(max = 2000) String notes,
        Boolean inRotation,
        Boolean focus,
        @Pattern(regexp = "A|D|B_MINOR|G|NONE", message = "A key is A, D, B_MINOR, G or NONE") String key) {

    /**
     * The length in seconds: as given, else a piobaireachd's size ({@code sizeLength}), else the
     * type's usual length ({@code usualLength}). Both are the piper's own, or the engine's default.
     */
    int resolvedLengthSeconds(Function<TuneType, Optional<Integer>> usualLength,
            ToIntFunction<PiobaireachdLength> sizeLength) {
        if (lengthSeconds != null) {
            return lengthSeconds;
        }
        if (type == TuneType.PIOBAIREACHD) {
            if (piobaireachdLength == null) {
                throw new IllegalArgumentException(
                        "A piobaireachd needs lengthSeconds or piobaireachdLength (SHORT, MEDIUM or LONG)");
            }
            return sizeLength.applyAsInt(piobaireachdLength);
        }
        return usualLength.apply(type).orElseThrow();
    }

    /**
     * The parts: as given, else (with no length given either) the type's usual parts, since the
     * usual length assumes them; else none. A piobaireachd has none.
     */
    Integer resolvedParts() {
        if (type == TuneType.PIOBAIREACHD) {
            if (parts != null) {
                throw new IllegalArgumentException("A piobaireachd is short, medium or long: it has no parts here");
            }
            return null;
        }
        if (parts != null) {
            return parts;
        }
        return lengthSeconds == null ? type.usualParts().orElseThrow() : null;
    }

    String resolvedNotes() {
        return Objects.requireNonNullElse(notes, "").strip();
    }

    /** The key given: null for NONE (or none given). */
    TuneKey resolvedKey() {
        return key == null || "NONE".equals(key) ? null : TuneKey.valueOf(key);
    }

    boolean resolvedInRotation() {
        return Objects.requireNonNullElse(inRotation, true);
    }
}
