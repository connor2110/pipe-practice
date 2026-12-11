package io.github.connor2110.pipepractice.api.tune;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

class TuneRequestTest {

    /** The engine's defaults, as if the piper had changed none. */
    private static final Function<TuneType, Optional<Integer>> USUAL =
            type -> type.defaultLength().map(length -> (int) length.toSeconds());
    private static final ToIntFunction<PiobaireachdLength> SIZES = size -> (int) size.length().toSeconds();

    @Test
    void thePipersOwnUsualLengthIsUsed() {
        assertThat(new TuneRequest("Reel", TuneType.REEL, null, null, null, null, null, null, null)
                .resolvedLengthSeconds(type -> Optional.of(48), SIZES)).isEqualTo(48);
    }

    @Test
    void aGivenLengthWins() {
        assertThat(new TuneRequest("Reel", TuneType.REEL, 55, null, null, null, null, null, null).resolvedLengthSeconds(USUAL, SIZES)).isEqualTo(55);
    }

    @Test
    void otherwiseTheTypesDefault() {
        assertThat(new TuneRequest("March", TuneType.MARCH_3_4, null, null, null, null, null, null, null).resolvedLengthSeconds(USUAL, SIZES))
                .isEqualTo(70);
    }

    @Test
    void aPiobaireachdIsShortMediumOrLong() {
        assertThat(new TuneRequest("P", TuneType.PIOBAIREACHD, null, PiobaireachdLength.LONG, null, null, null, null, null)
                .resolvedLengthSeconds(USUAL, SIZES)).isEqualTo(1200);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TuneRequest("P", TuneType.PIOBAIREACHD, null, null, null, null, null, null, null).resolvedLengthSeconds(USUAL, SIZES))
                .withMessageContaining("piobaireachdLength");
    }

    @Test
    void thePipersOwnPiobaireachdSizeIsUsed() {
        assertThat(new TuneRequest("P", TuneType.PIOBAIREACHD, null, PiobaireachdLength.MEDIUM, null, null, null, null, null)
                .resolvedLengthSeconds(USUAL, size -> 900)).isEqualTo(900);
    }

    @Test
    void aTuneGivenNoLengthHasItsTypesUsualParts() {
        assertThat(new TuneRequest("March", TuneType.MARCH_6_8, null, null, null, null, null, null, null).resolvedParts()).isEqualTo(4);
        assertThat(new TuneRequest("March", TuneType.MARCH_3_4, null, null, null, null, null, null, null).resolvedParts()).isEqualTo(2);
    }

    @Test
    void givenPartsAreKeptAndALengthAloneHasNone() {
        assertThat(new TuneRequest("Reel", TuneType.REEL, 70, null, 6, null, null, null, null).resolvedParts()).isEqualTo(6);
        assertThat(new TuneRequest("Reel", TuneType.REEL, 70, null, null, null, null, null, null).resolvedParts()).isNull();
    }

    @Test
    void aPiobaireachdHasNoParts() {
        assertThat(new TuneRequest("P", TuneType.PIOBAIREACHD, null, PiobaireachdLength.SHORT, null, null, null, null, null)
                .resolvedParts()).isNull();
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TuneRequest("P", TuneType.PIOBAIREACHD, null, PiobaireachdLength.SHORT, 3, null, null, null, null)
                        .resolvedParts())
                .withMessageContaining("no parts");
    }

    @Test
    void notesAndRotationHaveDefaults() {
        TuneRequest request = new TuneRequest("Jig", TuneType.JIG_6_8, null, null, null, null, null, null, null);

        assertThat(request.resolvedNotes()).isEmpty();
        assertThat(request.resolvedInRotation()).isTrue();
    }
}
