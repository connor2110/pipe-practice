package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.api.account.CurrentAccount;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Each piper sees only their own (migration V16, AccountScope): two accounts, made-up data in
 * each, and nothing of one reachable from the other, even by id.
 */
@DatabaseTest
class AccountsDatabaseTest {

    /** Stands in for sign-in: the tests say whose request it is. */
    static final class ActingAccount implements CurrentAccount {
        static volatile long acting = FIRST;

        @Override
        public long id() {
            return acting;
        }
    }

    @TestConfiguration
    static class Acting {
        @Bean
        @Primary
        CurrentAccount actingAccount() {
            return new ActingAccount();
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long second;

    @BeforeEach
    void twoAccounts() {
        Tables.empty(jdbc);
        second = jdbc.queryForObject(
                "INSERT INTO account (provider, subject) VALUES ('GOOGLE', 'made-up-subject') RETURNING id", Long.class);
        ActingAccount.acting = CurrentAccount.FIRST;
    }

    @AfterEach
    void backToTheFirst() {
        ActingAccount.acting = CurrentAccount.FIRST;
    }

    private void actAs(long account) {
        ActingAccount.acting = account;
    }

    private MvcTestResult send(String method, String path, String json) {
        var request = switch (method) {
            case "POST" -> mvc.post();
            case "PUT" -> mvc.put();
            default -> throw new IllegalArgumentException(method);
        };
        return request.uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private long addTune(String name) {
        var added = send("POST", "/tunes", "{\"name\": \"" + name + "\", \"type\": \"REEL\"}");
        assertThat(added).hasStatus(HttpStatus.CREATED);
        String location = added.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void anotherPipersTuneCantBeListedReadChangedOrDeleted() {
        long mine = addTune("Reel A");
        actAs(second);
        long theirs = addTune("Reel B");

        assertThat(mvc.get().uri("/tunes").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .containsExactly("Reel B");
        assertThat(mvc.get().uri("/tunes/" + mine).exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send("PUT", "/tunes/" + mine, "{\"name\": \"Taken\", \"type\": \"REEL\"}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/archive/tunes/" + mine).exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/archive/tunes/" + mine + "/restore").exchange()).hasStatus(HttpStatus.NOT_FOUND);

        actAs(CurrentAccount.FIRST);
        assertThat(mvc.get().uri("/tunes").exchange()).bodyJson().extractingPath("$[*].name").asArray()
                .containsExactly("Reel A");
        assertThat(mvc.get().uri("/tunes/" + theirs).exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(jdbc.queryForObject("SELECT account_id FROM tune WHERE id = ?", Long.class, theirs)).isEqualTo(second);
    }

    @Test
    void eachPiperHasTheirOwnSettingsAndUsualLengths() {
        assertThat(send("PUT", "/settings", "{\"usualMinutes\": 45, \"restSeconds\": 0, \"usualLengths\": {\"REEL\": 60}}"))
                .hasStatusOk();

        // A new account starts with the defaults, and changing them leaves the first's alone.
        actAs(second);
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .isLenientlyEqualTo("{\"usualMinutes\": 30, \"restSeconds\": 120, \"usualLengths\": {\"REEL\": 50}}");
        assertThat(send("PUT", "/settings", "{\"usualMinutes\": 20, \"usualLengths\": {\"REEL\": 55}}")).hasStatusOk();

        actAs(CurrentAccount.FIRST);
        assertThat(mvc.get().uri("/settings").exchange()).bodyJson()
                .isLenientlyEqualTo("{\"usualMinutes\": 45, \"restSeconds\": 0, \"usualLengths\": {\"REEL\": 60}}");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM settings", Integer.class)).isEqualTo(2);
    }

    @Test
    void plansRotateForEachPiperAndCantUseAnotherPipersSets() {
        long mine = addTune("Reel A");
        var set = send("POST", "/fixed-sets", "{\"name\": \"Set A\", \"tuneIds\": [" + mine + "], \"inRotation\": true}");
        assertThat(set).hasStatus(HttpStatus.CREATED);
        String setLocation = set.getResponse().getHeader("Location");
        long mySet = Long.parseLong(setLocation.substring(setLocation.lastIndexOf('/') + 1));
        assertThat(send("POST", "/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}"))
                .hasStatus(HttpStatus.CREATED);

        actAs(second);
        // Each piper's first plan is first in their own rotation.
        assertThat(send("POST", "/session-plans", "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}"))
                .hasStatus(HttpStatus.CREATED);
        assertThat(mvc.get().uri("/session-plans").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(1);
        // The first piper's set and tune are as good as not there.
        assertThat(send("POST", "/session-plans",
                "{\"name\": \"Plan B\", \"blocks\": [{\"kind\": \"FIXED_SET\", \"fixedSetId\": " + mySet + "}]}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send("POST", "/fixed-sets", "{\"name\": \"Set B\", \"tuneIds\": [" + mine + "], \"inRotation\": true}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri(setLocation).exchange()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void withoutSignInThereIsNoAccountToDelete() {
        assertThat(mvc.delete().uri("/account").exchange()).hasStatus(HttpStatus.CONFLICT);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM account WHERE id = 1", Integer.class)).isEqualTo(1);
    }

    @Test
    void aPipersLogHoldsOnlyTheirOwnTunes() {
        long mine = addTune("Reel A");
        actAs(second);
        addTune("Reel B");
        long plan = Long.parseLong(send("POST", "/session-plans",
                "{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"TYPE\", \"type\": \"REEL\"}]}")
                .getResponse().getHeader("Location").replaceAll(".*/", ""));

        assertThat(send("POST", "/sessions", """
                {"date": "2026-12-05", "lengthMinutes": 30, "sessionPlanId": %d,
                 "items": [{"tunes": [{"tuneId": %d, "played": true}]}]}
                """.formatted(plan, mine))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(mvc.get().uri("/sessions").param("from", "2026-12-01").param("to", "2026-12-31").exchange())
                .bodyJson().extractingPath("$.length()").isEqualTo(0);
    }
}
