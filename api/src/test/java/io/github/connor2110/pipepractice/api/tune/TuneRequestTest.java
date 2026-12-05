package io.github.connor2110.pipepractice.api.tune;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import org.junit.jupiter.api.Test;

class TuneRequestTest {

    @Test
    void aGivenLengthWins() {
        assertThat(new TuneRequest("Reel", TuneType.REEL, 55, null, null, null).resolvedLengthSeconds()).isEqualTo(55);
    }

    @Test
    void otherwiseTheTypesDefault() {
        assertThat(new TuneRequest("March", TuneType.MARCH_3_4, null, null, null, null).resolvedLengthSeconds())
                .isEqualTo(70);
    }

    @Test
    void aPiobaireachdIsShortMediumOrLong() {
        assertThat(new TuneRequest("P", TuneType.PIOBAIREACHD, null, PiobaireachdLength.LONG, null, null)
                .resolvedLengthSeconds()).isEqualTo(1200);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TuneRequest("P", TuneType.PIOBAIREACHD, null, null, null, null).resolvedLengthSeconds())
                .withMessageContaining("piobaireachdLength");
    }

    @Test
    void notesAndRotationHaveDefaults() {
        TuneRequest request = new TuneRequest("Jig", TuneType.JIG, null, null, null, null);

        assertThat(request.resolvedNotes()).isEmpty();
        assertThat(request.resolvedInRotation()).isTrue();
    }
}
