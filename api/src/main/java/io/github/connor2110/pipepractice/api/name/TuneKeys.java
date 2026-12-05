package io.github.connor2110.pipepractice.api.name;

import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Birl learns tune keys from pipers (Connor, 5 Dec 2026): each time a tune is saved in a key, that
 * is a vote for that key for its name (however it's typed) and type. A name whose votes agree is
 * suggested in that key. Only counts are kept, never who.
 */
@Service
public class TuneKeys {

    /** The share of a name's votes one key needs before it's suggested: two in three. */
    static final double AGREEMENT = 2.0 / 3;

    private final JdbcTemplate jdbc;

    TuneKeys(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** A tune was saved in this key. */
    @Transactional
    public void noteKey(String name, TuneType type, TuneKey key) {
        String typed = name.strip();
        if (typed.isEmpty()) {
            return;
        }
        jdbc.update("""
                INSERT INTO tune_name_key (name_key, type, key, votes) VALUES (?, ?, ?, 1)
                ON CONFLICT (name_key, type, key) DO UPDATE SET votes = tune_name_key.votes + 1
                """, UnlistedTuneNames.key(typed), type.name(), key.name());
    }

    /**
     * A tune no longer says it's in this key under this name and type (its key was changed, it was
     * renamed or retyped, or it was deleted): its vote is taken back.
     */
    @Transactional
    public void takeBack(String name, TuneType type, TuneKey key) {
        String nameKey = UnlistedTuneNames.key(name);
        // The last vote goes with its row; otherwise one fewer. (Deleted first, so a row of two
        // becomes one rather than none.)
        int deleted = jdbc.update("DELETE FROM tune_name_key WHERE name_key = ? AND type = ? AND key = ? AND votes = 1",
                nameKey, type.name(), key.name());
        if (deleted == 0) {
            jdbc.update("UPDATE tune_name_key SET votes = votes - 1 WHERE name_key = ? AND type = ? AND key = ?",
                    nameKey, type.name(), key.name());
        }
    }

    /** The key pipers agree a name is in, or null while they haven't said or don't agree. */
    @Transactional(readOnly = true)
    public TuneKey suggested(String name, TuneType type) {
        return suggested(List.of(new TuneNames.Suggestion(name, type))).get(0);
    }

    /**
     * For each name, in order, the key pipers agree it's in, or null: in one query, for the
     * suggestions while a name is typed.
     */
    @Transactional(readOnly = true)
    public List<TuneKey> suggested(List<TuneNames.Suggestion> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        record Votes(String nameKey, TuneType type, TuneKey key, int votes) {
        }
        List<String> keys = names.stream().map(name -> UnlistedTuneNames.key(name.name())).distinct().toList();
        List<Votes> votes = jdbc.query(
                "SELECT name_key, type, key, votes FROM tune_name_key WHERE name_key IN ("
                        + String.join(", ", Collections.nCopies(keys.size(), "?")) + ")",
                (row, i) -> new Votes(row.getString("name_key"), TuneType.valueOf(row.getString("type")),
                        TuneKey.valueOf(row.getString("key")), row.getInt("votes")),
                keys.toArray());
        Map<String, List<Votes>> byName = new HashMap<>();
        votes.forEach(vote -> byName.computeIfAbsent(vote.nameKey() + "/" + vote.type(), k -> new ArrayList<>()).add(vote));
        List<TuneKey> agreed = new ArrayList<>();
        for (TuneNames.Suggestion name : names) {
            List<Votes> forName = byName.getOrDefault(UnlistedTuneNames.key(name.name()) + "/" + name.type(), List.of());
            int total = forName.stream().mapToInt(Votes::votes).sum();
            Votes top = forName.stream().max((a, b) -> a.votes() != b.votes()
                    ? Integer.compare(a.votes(), b.votes()) : b.key().compareTo(a.key())).orElse(null);
            agreed.add(top == null || top.votes() < total * AGREEMENT ? null : top.key());
        }
        return agreed;
    }
}
