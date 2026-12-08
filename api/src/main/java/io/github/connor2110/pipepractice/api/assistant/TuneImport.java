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

    /**
     * How a tune's type is known: the catalogue; the piper's own list; the piper, in the chat,
     * which is final (builder note 32); CHOOSE when the list and the catalogue disagree, so the
     * piper picks; or UNKNOWN, not yet.
     */
    public enum Source { CATALOGUE, LIST, PIPER, CHOOSE, UNKNOWN }

    /** A type the piper can pick for a tune, and where it comes from: "LIST" or "CATALOGUE". */
    public record Choice(TuneType type, String from) {
    }

    /**
     * @param name as the catalogue spells it, or as the list did when the catalogue hasn't it
     * @param type null until the piper chooses one
     * @param choices for a tune whose type the piper picks: the types on offer (the list's and the
     *     catalogue's), shown as buttons; empty otherwise
     */
    public record Tune(String name, TuneType type, Source source, List<Choice> choices) {

        public Tune(String name, TuneType type, Source source) {
            this(name, type, source, List.of());
        }
    }
}
