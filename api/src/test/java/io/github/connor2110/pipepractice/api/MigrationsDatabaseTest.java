package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The migrations applied to a database holding data from before them, each in a schema of its own
 * so the app's schema is left alone.
 */
@DatabaseTest
class MigrationsDatabaseTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void aDateSetBeforeDatesHadNamesGetsOne() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS before_names CASCADE");
        migrate("before_names", "2");
        jdbc.update("UPDATE before_names.settings SET target_date = DATE '2027-03-14'");

        migrate("before_names", "3");

        assertThat(jdbc.queryForObject("SELECT target_name FROM before_names.settings", String.class))
                .isEqualTo("My date");
    }

    @Test
    void aTypeBlockOfSeveralSetsBecomesOneSet() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS before_one_item CASCADE");
        migrate("before_one_item", "14");
        jdbc.update("INSERT INTO before_one_item.session_plan (name, rotation_order) VALUES ('Plan A', 0)");
        long plan = jdbc.queryForObject("SELECT id FROM before_one_item.session_plan", Long.class);
        jdbc.update("INSERT INTO before_one_item.plan_block (session_plan_id, position, kind, tune_type, size, count) "
                + "VALUES (?, 0, 'TYPE', 'MARCH_6_8', 3, 2)", plan);
        jdbc.update("INSERT INTO before_one_item.plan_block (session_plan_id, position, kind, format_id, count) "
                + "VALUES (?, 1, 'FORMAT', 'msr', 2)", plan);
        // Piobaireachd stay items of their own: two stay two, and a "set of 2" becomes two.
        jdbc.update("INSERT INTO before_one_item.plan_block (session_plan_id, position, kind, tune_type, size, count) "
                + "VALUES (?, 2, 'TYPE', 'PIOBAIREACHD', 1, 2), (?, 3, 'TYPE', 'PIOBAIREACHD', 2, 1)", plan, plan);

        migrate("before_one_item", "15");

        assertThat(jdbc.queryForList("SELECT kind, size, count FROM before_one_item.plan_block ORDER BY position"))
                .extracting(row -> row.get("kind") + " " + row.get("size") + " " + row.get("count"))
                .containsExactly("TYPE 6 1", "FORMAT null 2", "TYPE 1 2", "TYPE 1 2");
    }

    @Test
    void everythingFromBeforeAccountsIsTheFirstAccounts() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS before_accounts CASCADE");
        migrate("before_accounts", "15");
        jdbc.update("UPDATE before_accounts.settings SET usual_minutes = 45");
        jdbc.update("INSERT INTO before_accounts.session_plan (name, rotation_order) VALUES ('Plan A', 1)");
        jdbc.update("INSERT INTO before_accounts.usual_length (type, length_seconds) VALUES ('REEL', 60)");

        migrate("before_accounts", "16");

        assertThat(jdbc.queryForList("SELECT id, provider FROM before_accounts.account"))
                .extracting(row -> row.get("id") + " " + row.get("provider")).containsExactly("1 null");
        assertThat(jdbc.queryForObject("SELECT account_id || ' ' || usual_minutes FROM before_accounts.settings", String.class))
                .isEqualTo("1 45");
        assertThat(jdbc.queryForObject("SELECT account_id FROM before_accounts.session_plan", Long.class)).isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT account_id FROM before_accounts.usual_length", Long.class)).isEqualTo(1L);
        // A second account can have its own plan first in its rotation, and its own settings.
        jdbc.update("INSERT INTO before_accounts.account (provider, subject) VALUES ('GOOGLE', 'made-up')");
        jdbc.update("INSERT INTO before_accounts.session_plan (name, rotation_order, account_id) VALUES ('Plan A', 1, 2)");
        jdbc.update("INSERT INTO before_accounts.settings (usual_minutes, account_id) VALUES (30, 2)");
    }

    @Test
    void everyJigBecomesA68JigAndAPipersOwnJigLengthHoldsForAllThree() {
        // Builder note 37 (Connor, 8 Dec 2026): what was typed "jig" becomes a 6/8 jig.
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS before_jigs CASCADE");
        migrate("before_jigs", "23");
        jdbc.update("INSERT INTO before_jigs.tune (account_id, name, type, length_seconds) VALUES (1, 'Made-up Jig', 'JIG', 65)");
        jdbc.update("INSERT INTO before_jigs.tune (account_id, name, type, length_seconds) VALUES (1, 'Made-up Reel', 'REEL', 50)");
        jdbc.update("INSERT INTO before_jigs.tune_name (name, type) VALUES ('Made-up Jig', 'JIG')");
        jdbc.update("INSERT INTO before_jigs.usual_length (account_id, type, length_seconds) VALUES (1, 'JIG', 70)");
        long format = jdbc.queryForObject("INSERT INTO before_jigs.format (account_id, name) VALUES (1, 'Air and jig') RETURNING id",
                Long.class);
        jdbc.update("INSERT INTO before_jigs.format_slot (format_id, position, type) VALUES (?, 0, 'SLOW_AIR'), (?, 1, 'JIG')",
                format, format);
        long plan = jdbc.queryForObject("INSERT INTO before_jigs.session_plan (account_id, name, rotation_order) "
                + "VALUES (1, 'Plan A', 1) RETURNING id", Long.class);
        jdbc.update("INSERT INTO before_jigs.plan_block (session_plan_id, position, kind, tune_type, size, count) "
                + "VALUES (?, 0, 'TYPE', 'JIG', 2, 1)", plan);
        jdbc.update("INSERT INTO before_jigs.assistant_proposal (id, account_id, kind, payload) VALUES "
                + "('00000000-0000-0000-0000-000000000001', 1, 'ADD_TUNES', '{\"type\":\"JIG\",\"name\":\"JIGGER\"}')");

        migrate("before_jigs", "24");

        assertThat(jdbc.queryForList("SELECT name || ' ' || type FROM before_jigs.tune ORDER BY id", String.class))
                .containsExactly("Made-up Jig JIG_6_8", "Made-up Reel REEL");
        assertThat(jdbc.queryForObject("SELECT type FROM before_jigs.tune_name", String.class)).isEqualTo("JIG_6_8");
        assertThat(jdbc.queryForList("SELECT type || ' ' || length_seconds FROM before_jigs.usual_length ORDER BY type",
                String.class)).containsExactly("JIG_12_8 70", "JIG_6_8 70", "JIG_9_8 70");
        assertThat(jdbc.queryForList("SELECT type FROM before_jigs.format_slot ORDER BY position", String.class))
                .containsExactly("SLOW_AIR", "JIG_6_8");
        assertThat(jdbc.queryForObject("SELECT tune_type FROM before_jigs.plan_block", String.class)).isEqualTo("JIG_6_8");
        // Only the type in a proposal's JSON, not a name that happens to hold the letters.
        assertThat(jdbc.queryForObject("SELECT payload FROM before_jigs.assistant_proposal", String.class))
                .isEqualTo("{\"type\":\"JIG_6_8\",\"name\":\"JIGGER\"}");
    }

    @Test
    void eachAccountsOneDateBecomesTheFirstInItsList() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP SCHEMA IF EXISTS before_dates CASCADE");
        migrate("before_dates", "26");
        jdbc.update("INSERT INTO before_dates.account (provider, subject) VALUES ('GOOGLE', 'made-up-2'), "
                + "('GOOGLE', 'made-up-3')");
        jdbc.update("UPDATE before_dates.settings SET target_date = DATE '2027-03-14', target_name = 'Winter competition'");
        // Account 2 had a date with a blank name; account 3 had none.
        jdbc.update("INSERT INTO before_dates.settings (usual_minutes, account_id, target_date, target_name) "
                + "VALUES (30, 2, DATE '2027-05-01', '  '), (30, 3, NULL, NULL)");

        migrate("before_dates", "27");

        assertThat(jdbc.queryForList("SELECT account_id, name, day FROM before_dates.ready_date ORDER BY account_id"))
                .extracting(row -> row.get("account_id") + " " + row.get("name") + " " + row.get("day"))
                .containsExactly("1 Winter competition 2027-03-14", "2 Date to be ready for 2027-05-01");
        // The old columns stay, for the release before (CLAUDE.md, "Migrations only add").
        assertThat(jdbc.queryForObject("SELECT target_name FROM before_dates.settings WHERE account_id = 1", String.class))
                .isEqualTo("Winter competition");
        // A date goes with its account.
        jdbc.update("DELETE FROM before_dates.account WHERE id = 2");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM before_dates.ready_date", Integer.class)).isEqualTo(1);
    }

    private void migrate(String schema, String target) {
        Flyway.configure().dataSource(dataSource).schemas(schema).target(target).load().migrate();
    }
}
