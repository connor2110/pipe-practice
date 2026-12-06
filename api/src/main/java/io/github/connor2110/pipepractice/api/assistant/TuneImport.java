package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.List;

/**
 * A proposal to add tunes from a list (DESIGN.md, "Import preview"): each tune as Birl placed it.
 *
 * @param tunes the tunes to add; one without a type needs the piper to choose ("Choose type")
 * @param alreadyHave names in the list the piper already has, left out
 */
public record TuneImport(List<Tune> tunes, List<String> alreadyHave) {

    /** How a tune's type is known: the catalogue, the piper's own list, or not yet. */
    public enum Source { CATALOGUE, LIST, UNKNOWN }

    /**
     * @param name as the catalogue spells it, or as the list did when the catalogue hasn't it
     * @param type null until the piper chooses one
     */
    public record Tune(String name, TuneType type, Source source) {
    }
}
