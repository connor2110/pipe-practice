package io.github.connor2110.pipepractice.api.name;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Searches the catalogue of well-known tune names, for the dropdown while a name is typed. */
@Service
public class TuneNames {

    static final int MAX_RESULTS = 20;

    /**
     * A suggestion: picking it fills in the tune's name and type, and its key if pipers agree on
     * one (left out of the JSON otherwise).
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Suggestion(String name, TuneType type, TuneKey key) {

        public Suggestion(String name, TuneType type) {
            this(name, type, null);
        }
    }

    private final TuneNameRepository names;
    private final TuneKeys keys;

    TuneNames(TuneNameRepository names, TuneKeys keys) {
        this.names = names;
        this.keys = keys;
    }

    /** Up to {@code limit} names containing {@code text}; none for blank text. */
    @Transactional(readOnly = true)
    public List<Suggestion> search(String text, int limit) {
        String typed = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
        if (typed.isEmpty()) {
            return List.of();
        }
        String literal = escapeLike(typed);
        int size = Math.clamp(limit, 1, MAX_RESULTS);
        return names.search("%" + literal + "%", literal + "%", PageRequest.of(0, size)).stream()
                .map(name -> new Suggestion(name.getName(), name.getType(), keys.suggested(name.getName(), name.getType())))
                .toList();
    }

    /** Typed % and _ are letters, not LIKE wildcards. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
