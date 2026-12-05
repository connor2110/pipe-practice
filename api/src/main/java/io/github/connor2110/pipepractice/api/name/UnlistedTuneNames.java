package io.github.connor2110.pipepractice.api.name;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tune names pipers add that the catalogue doesn't have (PLAN.md, "Learn from the names pipers
 * type"), counted so the most common can be checked and added to the catalogue. Only the name,
 * its type, how many times and when last: never who added it.
 */
@Service
public class UnlistedTuneNames {

    static final int MAX_RESULTS = 200;

    /** A name not in the catalogue: as first typed, its type, how many times added, and when last. */
    public record Unlisted(String name, TuneType type, int times, LocalDate lastAdded) {
    }

    /** Curly apostrophes and a backtick, each made a plain apostrophe by {@link #key}. */
    private static final String CURLY = "’‘`";
    private static final String PLAIN = "'''";

    /**
     * A catalogue name ({@code n.name}) made into a key the same way as {@link #key}, in SQL. Its two
     * parameters are {@link #CURLY} and {@link #PLAIN}.
     */
    private static final String CATALOGUE_KEY = "LOWER(REGEXP_REPLACE(BTRIM(TRANSLATE(n.name, ?, ?)), '\\s+', ' ', 'g'))";

    private final JdbcTemplate jdbc;

    UnlistedTuneNames(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** One name however it's typed: lowercased, spaces collapsed, curly apostrophes made plain. */
    static String key(String name) {
        String plain = name;
        for (int i = 0; i < CURLY.length(); i++) {
            plain = plain.replace(CURLY.charAt(i), '\'');
        }
        return plain.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** A piper has added (or renamed or retyped) a tune: counted if the catalogue hasn't the name. */
    @Transactional
    public void noteAdded(String name, TuneType type) {
        String typed = name.strip().replaceAll("\\s+", " ");
        if (typed.isEmpty() || inCatalogue(key(typed), type)) {
            return;
        }
        jdbc.update("""
                INSERT INTO unlisted_tune_name (name_key, type, name, times, last_added)
                VALUES (?, ?, ?, 1, CURRENT_DATE)
                ON CONFLICT (name_key, type)
                DO UPDATE SET times = unlisted_tune_name.times + 1, last_added = CURRENT_DATE
                """, key(typed), type.name(), typed);
    }

    private boolean inCatalogue(String key, TuneType type) {
        Boolean found = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM tune_name n WHERE " + CATALOGUE_KEY + " = ? AND n.type = ?)",
                Boolean.class, CURLY, PLAIN, key, type.name());
        return Boolean.TRUE.equals(found);
    }

    /**
     * Adds a name to the catalogue from the review (an admin's choice, PLAN.md). Already there, it's
     * left as it is. Resolves true if it was added.
     */
    @Transactional
    public boolean addToCatalogue(String name, TuneType type) {
        String typed = name.strip().replaceAll("\\s+", " ");
        if (typed.isEmpty() || typed.length() > TuneNameImport.MAX_NAME) {
            throw new IllegalArgumentException("A tune name is 1 to " + TuneNameImport.MAX_NAME + " characters");
        }
        return jdbc.update("""
                INSERT INTO tune_name (name, type, from_review) VALUES (?, ?, TRUE)
                ON CONFLICT (name, type) DO NOTHING
                """, typed, type.name()) > 0;
    }

    /** Takes a name off the list to review (dismissed, or added under another spelling). */
    @Transactional
    public void dismiss(String name, TuneType type) {
        jdbc.update("DELETE FROM unlisted_tune_name WHERE name_key = ? AND type = ?", key(name), type.name());
    }

    /** The names added to the catalogue from the review, alphabetically, to keep in the private file. */
    @Transactional(readOnly = true)
    public List<TuneNames.Suggestion> addedFromReview() {
        return jdbc.query("SELECT name, type FROM tune_name WHERE from_review ORDER BY LOWER(name), type",
                (row, i) -> new TuneNames.Suggestion(row.getString("name"), TuneType.valueOf(row.getString("type"))));
    }

    /**
     * The names to check, most added first, then the most recent. Any the catalogue has since
     * gained are left out.
     */
    @Transactional(readOnly = true)
    public List<Unlisted> mostAdded(int limit) {
        return jdbc.query("""
                SELECT u.name, u.type, u.times, u.last_added FROM unlisted_tune_name u
                WHERE NOT EXISTS (SELECT 1 FROM tune_name n WHERE %s = u.name_key AND n.type = u.type)
                ORDER BY u.times DESC, u.last_added DESC, u.name_key
                LIMIT ?
                """.formatted(CATALOGUE_KEY),
                (row, i) -> new Unlisted(row.getString("name"), TuneType.valueOf(row.getString("type")),
                        row.getInt("times"), row.getObject("last_added", LocalDate.class)),
                CURLY, PLAIN, Math.clamp(limit, 1, MAX_RESULTS));
    }
}
