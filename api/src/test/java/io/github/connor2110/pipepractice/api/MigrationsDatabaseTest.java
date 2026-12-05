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

    private void migrate(String schema, String target) {
        Flyway.configure().dataSource(dataSource).schemas(schema).target(target).load().migrate();
    }
}
