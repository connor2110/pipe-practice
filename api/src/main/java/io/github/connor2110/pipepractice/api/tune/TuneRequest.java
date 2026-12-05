package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
 * @param notes optional
 * @param inRotation optional, default true
 */
public record TuneRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull TuneType type,
        @Positive @Max(UsualLengths.MAX_SECONDS) Integer lengthSeconds,
        PiobaireachdLength piobaireachdLength,
        @Size(max = 2000) String notes,
        Boolean inRotation) {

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

    String resolvedNotes() {
        return Objects.requireNonNullElse(notes, "").strip();
    }

    boolean resolvedInRotation() {
        return Objects.requireNonNullElse(inRotation, true);
    }
}
