package io.github.connor2110.pipepractice.api;

import org.springframework.jdbc.core.JdbcTemplate;

/** Puts the database back to how the migrations leave it, for each database test. */
public final class Tables {

    private Tables() {
    }

    public static void empty(JdbcTemplate jdbc) {
        jdbc.execute("""
                TRUNCATE played_tune, played_item, practice_session, plan_block, session_plan, fixed_set_tune,
                    fixed_set, format_slot, format, tune, tune_name, unlisted_tune_name, tune_name_key, usual_length, piobaireachd_length,
                    assistant_proposal, assistant_month, shared_tune_list, ready_date, feedback
                RESTART IDENTITY CASCADE
                """);
        // Then accounts other than the first (their data went above: an account's cascade can't
        // remove a tune a set still holds, RESTRICT), and their settings with them.
        jdbc.update("DELETE FROM account WHERE id <> 1");
        // Deleting an account can remove account 1 itself: it comes back, unclaimed.
        jdbc.update("INSERT INTO account (id) VALUES (1) ON CONFLICT (id) DO NOTHING");
        jdbc.update("UPDATE settings SET usual_minutes = 30, target_date = NULL, target_name = NULL, advanced = FALSE, tune_keys = FALSE, rest_seconds = 120");
        jdbc.update("UPDATE account SET provider = NULL, subject = NULL, email = NULL, name = NULL WHERE id = 1");
    }
}
