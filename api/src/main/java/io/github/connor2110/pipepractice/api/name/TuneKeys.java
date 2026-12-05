package io.github.connor2110.pipepractice.api.name;

import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.List;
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

    /** The key pipers agree a name is in, or null while they haven't said or don't agree. */
    @Transactional(readOnly = true)
    public TuneKey suggested(String name, TuneType type) {
        record Votes(TuneKey key, int votes) {
        }
        List<Votes> votes = jdbc.query(
                "SELECT key, votes FROM tune_name_key WHERE name_key = ? AND type = ? ORDER BY votes DESC, key",
                (row, i) -> new Votes(TuneKey.valueOf(row.getString("key")), row.getInt("votes")),
                UnlistedTuneNames.key(name), type.name());
        int total = votes.stream().mapToInt(Votes::votes).sum();
        return votes.isEmpty() || votes.getFirst().votes() < total * AGREEMENT ? null : votes.getFirst().key();
    }
}
