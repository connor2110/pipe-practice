package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.account.CurrentAccount;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

/**
 * Tune lists a piper chose to share, to help improve Birl's imports (V21; Connor, 8 Dec 2026).
 * Kept only when the piper ticks "Share this list"; otherwise a file is read for its one message
 * and dropped. Each is the piper's own: in their data download, gone with their account, and
 * theirs to delete at any time.
 */
@Service
public class SharedTuneLists {

    private final JdbcTemplate jdbc;
    private final CurrentAccount account;
    private final ObjectMapper json;

    SharedTuneLists(JdbcTemplate jdbc, CurrentAccount account, ObjectMapper json) {
        this.jdbc = jdbc;
        this.account = account;
        this.json = json;
    }

    /** Keeps the file the piper shared, with the assistant's answer and what it proposed. */
    public void keep(UploadedFile file, Assistant.Reply reply) {
        jdbc.update("INSERT INTO shared_tune_list (account_id, file_name, pdf, text, reply, proposals) VALUES (?, ?, ?, ?, ?, ?)",
                account.id(), file.name(), file.isPdf() ? file.pdf() : null, file.isPdf() ? null : file.text(), reply.text(),
                json.writeValueAsString(reply.proposals()));
    }

    /** How many lists the piper has shared. */
    public int count() {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM shared_tune_list WHERE account_id = ?", Integer.class,
                account.id());
        return count == null ? 0 : count;
    }

    /** Deletes every list the piper has shared: how many there were. */
    public int deleteAll() {
        return jdbc.update("DELETE FROM shared_tune_list WHERE account_id = ?", account.id());
    }
}
