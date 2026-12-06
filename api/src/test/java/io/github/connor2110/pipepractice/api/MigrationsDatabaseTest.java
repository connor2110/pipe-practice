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

    private void migrate(String schema, String target) {
        Flyway.configure().dataSource(dataSource).schemas(schema).target(target).load().migrate();
    }
}
