package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Objects;

/**
 * A tune to add or change.
 *
 * @param lengthSeconds the length; leave it out for the type's default
 * @param piobaireachdLength for a piobaireachd with no {@code lengthSeconds}: SHORT, MEDIUM or LONG
 * @param notes optional
 * @param inRotation optional, default true
 */
public record TuneRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull TuneType type,
        @Positive Integer lengthSeconds,
        PiobaireachdLength piobaireachdLength,
        @Size(max = 2000) String notes,
        Boolean inRotation) {

    /** The length in seconds: as given, else a piobaireachd's size, else the type's default. */
    int resolvedLengthSeconds() {
        if (lengthSeconds != null) {
            return lengthSeconds;
        }
        if (type == TuneType.PIOBAIREACHD) {
            if (piobaireachdLength == null) {
                throw new IllegalArgumentException(
                        "A piobaireachd needs lengthSeconds or piobaireachdLength (SHORT, MEDIUM or LONG)");
            }
            return (int) piobaireachdLength.length().toSeconds();
        }
        return (int) type.defaultLength().orElseThrow().toSeconds();
    }

    String resolvedNotes() {
        return Objects.requireNonNullElse(notes, "").strip();
    }

    boolean resolvedInRotation() {
        return Objects.requireNonNullElse(inRotation, true);
    }
}
