package io.github.connor2110.pipepractice.engine.log;

import io.github.connor2110.pipepractice.engine.model.Checks;

/**
 * One tune of a logged item, marked played or not. A partial run marks only the tunes actually
 * played; the others get no play and no pairing.
 */
public record PlayedTune(String tuneId, boolean played) {

    public PlayedTune {
        Checks.requireText(tuneId, "A played tune needs a tune id");
    }
}
