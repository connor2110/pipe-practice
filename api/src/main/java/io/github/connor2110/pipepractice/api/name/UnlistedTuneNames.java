package io.github.connor2110.pipepractice.api.name;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    /**
     * A name not in the catalogue: as typed, its type, how many times added, and when last.
     *
     * @param name the spelling added most (the first typed, on a tie)
     * @param times how many times, all its spellings together
     * @param alsoTyped the other spellings pipers used for it, most added first
     */
    public record Unlisted(String name, TuneType type, int times, LocalDate lastAdded, List<String> alsoTyped,
            List<TuneType> catalogueTypes) {

        public Unlisted {
            alsoTyped = List.copyOf(alsoTyped);
        }
    }

    /** Curly apostrophes and a backtick, each made a plain apostrophe by {@link #key}. */
    private static final String CURLY = "’‘`";
    private static final String PLAIN = "'''";

    /**
     * A catalogue name ({@code n.name}) made into a key the same way as {@link #key}, in SQL. Its two
     * parameters are {@link #CURLY} and {@link #PLAIN}.
     */
    private static final String CATALOGUE_KEY = "LOWER(REGEXP_REPLACE(BTRIM(TRANSLATE(n.name, ?, ?)), '\\s+', ' ', 'g'))";

    /**
     * A catalogue name's key without a leading "the ": a name with and without it is the same tune
     * (Connor, 5 Dec 2026), so "The Duchess of Edinburgh" is the catalogue's "Duchess of Edinburgh".
     */
    private static final String CATALOGUE_KEY_NO_THE = "REGEXP_REPLACE(" + CATALOGUE_KEY + ", '^the ', '')";

    /** A key without a leading "the ", as {@link #CATALOGUE_KEY_NO_THE} does in SQL. */
    static String withoutThe(String key) {
        return key.startsWith("the ") ? key.substring(4) : key;
    }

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

    /**
     * The catalogue's entries for this name exactly, however it's cased or spaced, and with or
     * without a leading "The" (the same tune): for the assistant's import, which must place a name
     * from the catalogue or not at all. Several when one name is in the catalogue under two types.
     */
    public List<TuneNames.Suggestion> matching(String name) {
        return jdbc.query("SELECT n.name, n.type FROM tune_name n WHERE " + CATALOGUE_KEY_NO_THE + " = ? ORDER BY n.name, n.type",
                (row, i) -> new TuneNames.Suggestion(row.getString(1), TuneType.valueOf(row.getString(2))),
                CURLY, PLAIN, withoutThe(key(name)));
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
                "SELECT EXISTS (SELECT 1 FROM tune_name n WHERE " + CATALOGUE_KEY_NO_THE + " = ? AND n.type = ?)",
                Boolean.class, CURLY, PLAIN, withoutThe(key), type.name());
        return Boolean.TRUE.equals(found);
    }

    /**
     * Adds a name to the catalogue from the review (an admin's choice, PLAN.md). Already there, it's
     * left as it is. Resolves true if it was added.
     */
    @Transactional
    public boolean addToCatalogue(String name, TuneType type) {
        return addToCatalogue(name, type, false);
    }

    /**
     * The same, and with {@code instead}, the type wins (Connor, 11 Dec 2026: "If someone changes
     * the type on review screen then that should win"): the catalogue's other types for the name go,
     * however it's spelt with or without "The", and loading the private file at start doesn't bring
     * them back (TuneNameImport). Without it, a second type is added beside the first, as some
     * tunes are rightly under two.
     */
    @Transactional
    public boolean addToCatalogue(String name, TuneType type, boolean instead) {
        String typed = name.strip().replaceAll("\\s+", " ");
        if (typed.isEmpty() || typed.length() > TuneNameImport.MAX_NAME) {
            throw new IllegalArgumentException("A tune name is 1 to " + TuneNameImport.MAX_NAME + " characters");
        }
        boolean added = jdbc.update("""
                INSERT INTO tune_name (name, type, from_review, replaces_others) VALUES (?, ?, TRUE, ?)
                ON CONFLICT (name, type) DO NOTHING
                """, typed, type.name(), instead) > 0;
        if (instead) {
            jdbc.update("UPDATE tune_name SET from_review = TRUE, replaces_others = TRUE WHERE name = ? AND type = ?",
                    typed, type.name());
            jdbc.update("DELETE FROM tune_name n WHERE " + CATALOGUE_KEY_NO_THE + " = ? AND n.type <> ?",
                    CURLY, PLAIN, withoutThe(key(typed)), type.name());
        }
        return added;
    }

    /** The types the catalogue has this name under, with or without "The", in TuneType's order. */
    List<TuneType> catalogueTypes(String name) {
        return jdbc.queryForList("SELECT DISTINCT n.type FROM tune_name n WHERE " + CATALOGUE_KEY_NO_THE + " = ?",
                String.class, CURLY, PLAIN, withoutThe(key(name))).stream().map(TuneType::valueOf).sorted().toList();
    }

    /** Each name whose reviewed type wins over the file's (by its key without "The"), and that type. */
    Map<String, TuneType> reviewedTypesThatWin() {
        Map<String, TuneType> wins = new java.util.HashMap<>();
        jdbc.query("SELECT name, type FROM tune_name WHERE replaces_others", row -> {
            wins.put(withoutThe(key(row.getString("name"))), TuneType.valueOf(row.getString("type")));
        });
        return wins;
    }

    /** Takes a name off the list to review (dismissed, or added under another spelling). */
    @Transactional
    public void dismiss(String name, TuneType type) {
        // Every spelling of it goes (PLAN.md: spellings of one tune are grouped).
        String loose = looseKey(name);
        List<String> keys = jdbc.queryForList("SELECT name_key FROM unlisted_tune_name WHERE type = ?", String.class,
                type.name());
        keys.stream().filter(nameKey -> looseKey(nameKey).equals(loose)).forEach(nameKey -> jdbc.update(
                "DELETE FROM unlisted_tune_name WHERE name_key = ? AND type = ?", nameKey, type.name()));
    }

    /**
     * Looser than {@link #key}, for grouping spellings of one tune: no possessive 's or other
     * apostrophes, punctuation as spaces, no "The" at either end, and no spaces at all. So "The
     * 79th's Farewell", "79th Farewell, The" and "79th farewell" are one.
     */
    static String looseKey(String name) {
        String loose = key(name).replaceAll("'s\\b", "").replace("'", "")
                .replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
        loose = loose.replaceAll("^the ", "").replaceAll(" the$", "");
        return loose.replace(" ", "");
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
        List<Unlisted> rows = jdbc.query("""
                SELECT u.name, u.type, u.times, u.last_added FROM unlisted_tune_name u
                WHERE NOT EXISTS (SELECT 1 FROM tune_name n
                                  WHERE %s = REGEXP_REPLACE(u.name_key, '^the ', '') AND n.type = u.type)
                ORDER BY u.times DESC, u.last_added DESC, u.name_key
                """.formatted(CATALOGUE_KEY_NO_THE),
                (row, i) -> new Unlisted(row.getString("name"), TuneType.valueOf(row.getString("type")),
                        row.getInt("times"), row.getObject("last_added", LocalDate.class), List.of(), List.of()),
                CURLY, PLAIN);
        // Spellings of one tune (same type, same loose key) as one row: the most added spelling
        // first (the rows come most added first), the others listed with it.
        Map<String, List<Unlisted>> groups = new LinkedHashMap<>();
        rows.forEach(row -> groups.computeIfAbsent(row.type() + "/" + looseKey(row.name()), k -> new ArrayList<>()).add(row));
        return groups.values().stream()
                .map(group -> new Unlisted(group.getFirst().name(), group.getFirst().type(),
                        group.stream().mapToInt(Unlisted::times).sum(),
                        group.stream().map(Unlisted::lastAdded).max(Comparator.naturalOrder()).orElseThrow(),
                        group.stream().skip(1).map(Unlisted::name).toList(),
                        catalogueTypes(group.getFirst().name())))
                .sorted(Comparator.comparingInt(Unlisted::times).reversed()
                        .thenComparing(Unlisted::lastAdded, Comparator.reverseOrder()))
                .limit(Math.clamp(limit, 1, MAX_RESULTS))
                .toList();
    }
}
