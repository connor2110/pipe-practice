package io.github.connor2110.pipepractice.api.tune;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import org.junit.jupiter.api.Test;

/** A made-up tune as the engine sees it. */
class TuneEntityTest {

    @Test
    void aFocusTuneIsOneToTheEngineOnlyWhileAdvancedIsOn() {
        TuneEntity tune = new TuneEntity("Made-up Reel", TuneType.REEL, 50, 4, "", true);
        tune.setFocus(true);

        assertThat(tune.toEngine(true).focus()).isTrue();
        assertThat(tune.toEngine(false).focus()).isFalse();
        tune.setFocus(false);
        assertThat(tune.toEngine(true).focus()).isFalse();
    }
}
