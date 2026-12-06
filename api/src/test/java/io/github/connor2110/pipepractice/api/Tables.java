package io.github.connor2110.pipepractice.api;

import org.springframework.jdbc.core.JdbcTemplate;

/** Puts the database back to how the migrations leave it, for each database test. */
final class Tables {

    private Tables() {
    }

    static void empty(JdbcTemplate jdbc) {
        // Accounts other than the first go, with everything of theirs.
        jdbc.update("DELETE FROM account WHERE id <> 1");
        jdbc.execute("""
                TRUNCATE played_tune, played_item, practice_session, plan_block, session_plan, fixed_set_tune,
                    fixed_set, format_slot, format, tune, tune_name, unlisted_tune_name, tune_name_key, usual_length, piobaireachd_length
                RESTART IDENTITY CASCADE
                """);
        jdbc.update("UPDATE settings SET usual_minutes = 30, target_date = NULL, target_name = NULL, advanced = FALSE, tune_keys = FALSE, rest_seconds = 120");
        jdbc.update("UPDATE account SET provider = NULL, subject = NULL, email = NULL, name = NULL WHERE id = 1");
    }
}
