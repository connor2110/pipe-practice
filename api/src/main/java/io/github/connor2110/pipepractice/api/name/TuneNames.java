package io.github.connor2110.pipepractice.api.name;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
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

    /**
     * How alike (pg_trgm similarity, 0 to 1) a catalogue name must be to count as near: a
     * misspelling ("cairnmore feryman") passes; a different tune sharing a word or two doesn't.
     */
    static final double NEAR = 0.35;

    private final TuneNameRepository names;
    private final TuneKeys keys;
    private final JdbcTemplate jdbc;

    TuneNames(TuneNameRepository names, TuneKeys keys, JdbcTemplate jdbc) {
        this.names = names;
        this.keys = keys;
        this.jdbc = jdbc;
    }

    /**
     * Up to {@code limit} catalogue names spelt like {@code text}, most alike first (V20, trigram
     * similarity): for a name the search doesn't find, such as a misspelling. Short text has none.
     */
    @Transactional(readOnly = true)
    public List<Suggestion> near(String text, int limit) {
        String typed = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
        if (typed.length() < 3) {
            return List.of();
        }
        return jdbc.query("""
                SELECT name, type FROM tune_name
                WHERE lower(name) % ? AND similarity(lower(name), ?) >= ?
                ORDER BY similarity(lower(name), ?) DESC, name
                LIMIT ?
                """, (row, i) -> new Suggestion(row.getString(1), TuneType.valueOf(row.getString(2))),
                typed, typed, NEAR, typed, Math.clamp(limit, 1, MAX_RESULTS));
    }

    /** Up to {@code limit} names containing {@code text}; none for blank text. */
    @Transactional(readOnly = true)
    public List<Suggestion> search(String text, int limit) {
        String typed = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
        if (typed.isEmpty()) {
            return List.of();
        }
        int size = Math.clamp(limit, 1, MAX_RESULTS);
        // As typed; and, for text starting with "the", also without it (Connor, 5 Dec 2026): the
        // catalogue holds "Duchess of Edinburgh", which "the duchess" must find. As typed first.
        Map<String, Suggestion> merged = new LinkedHashMap<>();
        List<String> searches = new ArrayList<>(List.of(typed));
        withoutThe(typed).ifPresent(searches::add);
        for (String search : searches) {
            String literal = escapeLike(search);
            names.search("%" + literal + "%", literal + "%", PageRequest.of(0, size)).forEach(name ->
                    merged.putIfAbsent(name.getName() + "/" + name.getType(), new Suggestion(name.getName(), name.getType())));
        }
        List<Suggestion> found = merged.values().stream().limit(size).toList();
        // Their keys, where pipers agree, in one query.
        List<TuneKey> agreed = keys.suggested(found);
        return IntStream.range(0, found.size())
                .mapToObj(i -> new Suggestion(found.get(i).name(), found.get(i).type(), agreed.get(i)))
                .toList();
    }

    /** Lowercased text without a leading "the ", if it had one and anything follows. */
    static Optional<String> withoutThe(String lowercase) {
        return lowercase.startsWith("the ") && !lowercase.substring(4).isBlank()
                ? Optional.of(lowercase.substring(4).strip())
                : Optional.empty();
    }

    /** Typed % and _ are letters, not LIKE wildcards. */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
