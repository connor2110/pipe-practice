package io.github.connor2110.pipepractice.api.name;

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

    /** A suggestion: picking it fills in the tune's name and type. */
    public record Suggestion(String name, TuneType type) {
    }

    private final TuneNameRepository names;

    TuneNames(TuneNameRepository names) {
        this.names = names;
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
                .map(name -> new Suggestion(name.getName(), name.getType()))
                .toList();
    }

    /** Typed % and _ are letters, not LIKE wildcards. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
