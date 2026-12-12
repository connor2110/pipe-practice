package io.github.connor2110.pipepractice.loadtest;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.api.PipePracticeApplication;
import jakarta.servlet.http.Cookie;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The load test's pieces against the real app and schema, as the load test uses them: the seed
 * (deploy/loadtest/seed.sql) on a migrated database, then a seeded piper signs in by the test-only
 * way in, with sign-in on as on the server (a made-up Google client), and does what k6's piper does
 * (deploy/loadtest/pipers.js): Tonight, a session started and ticked, Progress, Repertoire.
 * Skipped without Docker, like the API's database tests; CI runs it.
 */
@SpringBootTest(classes = PipePracticeApplication.class, properties = {
        "spring.datasource.hikari.maximum-pool-size=4",
        "GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret",
        "BIRL_LOADTEST=yes"})
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LoadTestDatabaseTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String seeded;

    /**
     * Today as the database has it: the seed dates its nights from Postgres's current_date, so a
     * JVM in another time zone can't disagree with it (drone's review of #188).
     */
    private String today;

    /** Read once, right after the seed and before any test plays a night, so test order can't matter. */
    private List<Long> nightsSeeded;
    private long seededFromToday;

    @BeforeAll
    void seed(@Autowired DataSource dataSource) throws Exception {
        // One connection: the seed's function lives in that connection's pg_temp.
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(Files.readString(Path.of(System.getProperty("birl.loadtest.seed"))));
            try (ResultSet result = statement.executeQuery("SELECT pg_temp.seed_load_test_pipers(3)")) {
                result.next();
                seeded = result.getString(1);
            }
        }
        today = jdbc.queryForObject("SELECT current_date::text", String.class);
        nightsSeeded = jdbc.queryForList("SELECT count(*) FROM practice_session GROUP BY account_id", Long.class);
        seededFromToday = jdbc.queryForObject("SELECT count(*) FROM practice_session WHERE date >= current_date", Long.class);
    }

    @Test
    void seedsEachPiperARepertoireAndAYear() {
        assertThat(seeded).startsWith("3 load-test pipers");
        assertThat(jdbc.queryForList("SELECT subject FROM account WHERE provider = 'GOOGLE' ORDER BY id", String.class))
                .containsExactly("loadtest-1", "loadtest-2", "loadtest-3");
        assertThat(jdbc.queryForList("SELECT count(*) FROM tune t JOIN account a ON a.id = t.account_id "
                + "GROUP BY a.id ORDER BY a.id", Long.class)).containsExactly(37L, 44L, 51L);
        for (String table : List.of("fixed_set", "session_plan", "settings")) {
            assertThat(jdbc.queryForObject("SELECT count(DISTINCT account_id) FROM " + table
                    + " WHERE account_id IN (SELECT id FROM account WHERE provider = 'GOOGLE')", Long.class)).as(table).isEqualTo(3);
        }
        // Most of a year's nights, and none of today's, which the load test plays.
        assertThat(nightsSeeded).allSatisfy(nights -> assertThat(nights).isBetween(250L, 330L));
        assertThat(seededFromToday).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM played_item WHERE NOT EXISTS "
                + "(SELECT 1 FROM played_tune pt WHERE pt.played_item_id = played_item.id)", Long.class)).isZero();
        // Every tune logged is the piper's own.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM played_tune pt JOIN played_item pi ON pi.id = pt.played_item_id "
                + "JOIN practice_session s ON s.id = pi.practice_session_id JOIN tune t ON t.id = pt.tune_id "
                + "WHERE t.account_id <> s.account_id", Long.class)).isZero();
    }

    @Test
    void aSeededPiperSignsInAndPractises() throws Exception {
        MvcTestResult signIn = mvc.post().uri("/loadtest/sign-in?subject=loadtest-2").exchange();
        assertThat(signIn).hasStatus(204);
        Cookie session = signIn.getResponse().getCookie("SESSION");
        assertThat(session).isNotNull();

        // Opening the app: the account (which sets the CSRF cookie), as the app does first.
        MvcTestResult account = mvc.get().uri("/account").cookie(session).exchange();
        assertThat(account).hasStatusOk().bodyJson().extractingPath("$.email").isEqualTo("loadtest-2@loadtest.invalid");
        Cookie xsrf = account.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();

        assertThat(mvc.get().uri("/tunes").cookie(session)).hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(44);

        MvcTestResult tonight = mvc.post().uri("/sessions/recommend").cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .contentType(MediaType.APPLICATION_JSON).content("{\"date\": \"" + today + "\"}").exchange();
        assertThat(tonight).hasStatusOk();
        JsonNode recommendation = JSON.readTree(tonight.getResponse().getContentAsString());
        List<String> items = new ArrayList<>();
        for (JsonNode item : recommendation.get("items")) {
            if (!"TIMED".equals(item.get("kind").asString()) && !item.get("tunes").isEmpty()) {
                List<String> tunes = new ArrayList<>();
                item.get("tunes").forEach(tune -> tunes.add("{\"tuneId\": " + tune.get("id").asLong() + ", \"played\": false}"));
                String set = item.get("fixedSetId").isNull() ? "null" : item.get("fixedSetId").asString();
                items.add("{\"fixedSetId\": " + set + ", \"tunes\": [" + String.join(", ", tunes) + "]}");
            }
        }
        assertThat(items).isNotEmpty();

        MvcTestResult started = mvc.post().uri("/sessions").cookie(session, xsrf).header("X-XSRF-TOKEN", xsrf.getValue())
                .header("Idempotency-Key", "loadtest-2-made-up-key").contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"" + today + "\", \"lengthMinutes\": " + recommendation.get("lengthSeconds").asInt() / 60
                        + ", \"sessionPlanId\": " + recommendation.get("plan").get("id").asLong()
                        + ", \"items\": [" + String.join(", ", items) + "]}")
                .exchange();
        assertThat(started).hasStatus(201);
        long id = JSON.readTree(started.getResponse().getContentAsString()).get("id").asLong();
        assertThat(mvc.patch().uri("/sessions/" + id + "/items/0/tunes/0").cookie(session, xsrf)
                .header("X-XSRF-TOKEN", xsrf.getValue()).contentType(MediaType.APPLICATION_JSON).content("{\"played\": true}"))
                .hasStatusOk().bodyJson().extractingPath("$.items[0].tunes[0].played").isEqualTo(true);

        assertThat(mvc.get().uri("/progress?date=" + today).cookie(session)).hasStatusOk();
        assertThat(mvc.get().uri("/progress/calendar?date=" + today + "&month=" + today.substring(0, 7)).cookie(session))
                .hasStatusOk();
        assertThat(mvc.get().uri("/fixed-sets").cookie(session)).hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(3);
        assertThat(mvc.get().uri("/settings").cookie(session)).hasStatusOk();
        assertThat(mvc.get().uri("/sessions?from=" + today + "&to=" + today).cookie(session))
                .hasStatusOk().bodyJson().extractingPath("$.length()").isEqualTo(1);
    }

    @Test
    void withoutItNobodyIsSignedIn() {
        assertThat(mvc.get().uri("/tunes")).hasStatus(401);
        assertThat(mvc.post().uri("/loadtest/sign-in?subject=104857392018475629384")).hasStatus(400);
    }
}
