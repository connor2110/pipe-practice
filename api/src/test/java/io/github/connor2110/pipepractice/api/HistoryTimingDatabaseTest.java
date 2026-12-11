package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Builder note 50, point 1: how Tonight copes with a long history. One made-up account, 100 nights
 * of 8 items, then about three years (1,000 nights): the SQL statements and the time for
 * /sessions/recommend at each. The statement count must not grow with the log; the times are
 * printed, for the planning session, not held to a target.
 */
@DatabaseTest
@TestPropertySource(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class HistoryTimingDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManagerFactory entities;

    private static final String TONIGHT = "2027-12-01";

    @Test
    void tonightsStatementsDontGrowWithTheLog() {
        Tables.empty(jdbc);
        String[][] repertoire = {
            {"MARCH_2_4", "2/4 March"}, {"STRATHSPEY", "Strathspey"}, {"REEL", "Reel"}, {"MARCH_3_4", "3/4 March"},
            {"MARCH_6_8", "6/8 March"}, {"HORNPIPE", "Hornpipe"}, {"JIG_6_8", "Jig"}, {"SLOW_AIR", "Slow Air"},
        };
        for (String[] type : repertoire) {
            for (char letter = 'A'; letter <= 'E'; letter++) {
                mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"%s %s\", \"type\": \"%s\"}".formatted(type[1], letter, type[0])).exchange();
            }
        }
        mvc.post().uri("/session-plans").contentType(MediaType.APPLICATION_JSON).content("""
                {"name": "Plan A", "blocks": [{"kind": "FORMAT", "format": "msr"},
                 {"kind": "TYPE", "type": "MARCH_3_4", "size": 2}, {"kind": "FORMAT", "format": "hornpipe-and-jig"},
                 {"kind": "TYPE", "type": "SLOW_AIR"}]}""").exchange();

        logNights(0, 100);
        Measured hundred = measure();
        logNights(100, 1000);
        Measured thousand = measure();

        System.out.printf("Tonight with %d nights: %d statements, %d ms (median of 5; first %d ms)%n",
                100, hundred.statements(), hundred.medianMillis(), hundred.firstMillis());
        System.out.printf("Tonight with %d nights: %d statements, %d ms (median of 5; first %d ms)%n",
                1000, thousand.statements(), thousand.medianMillis(), thousand.firstMillis());
        assertThat(thousand.statements()).as("statements for one Tonight, 1,000 nights against 100")
                .isEqualTo(hundred.statements());
    }

    /** Nights from `from` (inclusive) to `to` (exclusive) days before tonight: 8 items of one tune each. */
    private void logNights(int from, int to) {
        long account = jdbc.queryForObject("SELECT account_id FROM tune LIMIT 1", Long.class);
        jdbc.update("""
                INSERT INTO practice_session (date, length_minutes, account_id)
                SELECT DATE '%s' - g, 30, ? FROM generate_series(?, ? - 1) g""".formatted(TONIGHT), account, from + 1, to + 1);
        jdbc.update("""
                INSERT INTO played_item (practice_session_id, position)
                SELECT s.id, p FROM practice_session s CROSS JOIN generate_series(0, 7) p
                WHERE NOT EXISTS (SELECT 1 FROM played_item i WHERE i.practice_session_id = s.id)""");
        List<Long> tunes = jdbc.queryForList("SELECT id FROM tune ORDER BY id", Long.class);
        jdbc.update("""
                INSERT INTO played_tune (played_item_id, position, tune_id, played)
                SELECT i.id, 0, (ARRAY[%s])[1 + (i.id %% %d)], TRUE FROM played_item i
                WHERE NOT EXISTS (SELECT 1 FROM played_tune t WHERE t.played_item_id = i.id)"""
                .formatted(String.join(",", tunes.stream().map(String::valueOf).toList()), tunes.size()));
    }

    record Measured(long statements, long firstMillis, long medianMillis) {
    }

    /** One Tonight's SQL statements, then the time for five more. */
    private Measured measure() {
        Statistics stats = entities.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        long start = System.nanoTime();
        assertThat(mvc.post().uri("/sessions/recommend").contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"" + TONIGHT + "\"}").exchange()).hasStatusOk();
        long first = (System.nanoTime() - start) / 1_000_000;
        long statements = stats.getPrepareStatementCount();
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            start = System.nanoTime();
            mvc.post().uri("/sessions/recommend").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"date\": \"" + TONIGHT + "\"}").exchange();
            times.add((System.nanoTime() - start) / 1_000_000);
        }
        times.sort(null);
        return new Measured(statements, first, times.get(2));
    }
}
