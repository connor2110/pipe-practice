package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;

/**
 * A tune as the API returns it.
 *
 * @param parts empty for a piobaireachd, and for a tune added before parts were stored
 */
public record TuneResponse(long id, String name, TuneType type, int lengthSeconds, Integer parts, String notes,
        boolean inRotation, boolean focus, TuneKey key, long version) {

    static TuneResponse of(TuneEntity tune) {
        return new TuneResponse(tune.getId(), tune.getName(), tune.getType(), tune.getLengthSeconds(), tune.getParts(),
                tune.getNotes(), tune.isInRotation(), tune.isFocus(), tune.getKey(), tune.getVersion());
    }
}
