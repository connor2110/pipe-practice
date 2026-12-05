package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.TuneType;

/** A tune as the API returns it. */
public record TuneResponse(long id, String name, TuneType type, int lengthSeconds, String notes, boolean inRotation) {

    static TuneResponse of(TuneEntity tune) {
        return new TuneResponse(tune.getId(), tune.getName(), tune.getType(), tune.getLengthSeconds(), tune.getNotes(),
                tune.isInRotation());
    }
}
