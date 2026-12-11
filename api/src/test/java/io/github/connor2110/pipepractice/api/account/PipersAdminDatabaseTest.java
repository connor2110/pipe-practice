package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import io.github.connor2110.pipepractice.api.DatabaseTest;
import io.github.connor2110.pipepractice.api.Tables;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * The Admin tab's pipers (builder note 57), signed in as on the server: the admin sees how many
 * signed up and how much each uses Birl, as counts and days only, the demo account left out; anyone
 * else is refused. All data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret",
    "BIRL_ADMIN_ACCOUNTS=1", "BIRL_ADMIN_PIPERS=true", "BIRL_ASSISTANT_MONTHLY_MESSAGES=40"})
class PipersAdminDatabaseTest {

    private static final ClientRegistration GOOGLE = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId("made-up-client").clientSecret("made-up-secret").build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Accounts accounts;

    private final LocalDate today = LocalDate.now(ZoneId.of("Europe/London"));

    private static RequestPostProcessor as(String subject) {
        return oidcLogin().clientRegistration(GOOGLE).idToken(token -> token.subject(subject));
    }

    private long account(String subject) {
        return jdbc.queryForObject("SELECT id FROM account WHERE subject = ?", Long.class, subject);
    }

    /** A night with one tune: played or not. */
    private void night(long account, LocalDate date, boolean played) {
        long tune = jdbc.queryForObject("INSERT INTO tune (name, type, length_seconds, account_id) VALUES "
                + "('Made-up Secret Reel', 'REEL', 50, ?) RETURNING id", Long.class, account);
        long session = jdbc.queryForObject("INSERT INTO practice_session (date, account_id) VALUES (?, ?) RETURNING id",
                Long.class, date, account);
        long item = jdbc.queryForObject("INSERT INTO played_item (practice_session_id, position) VALUES (?, 0) RETURNING id",
                Long.class, session);
        jdbc.update("INSERT INTO played_tune (played_item_id, position, tune_id, played) VALUES (?, 0, ?, ?)", item, tune, played);
    }

    @BeforeEach
    void pipers() {
        Tables.empty(jdbc);
        // The first to sign in is account 1: the admin here.
        accounts.signIn("GOOGLE", "made-up-admin", "admin@example.com", "Made-up Admin");
        accounts.signIn("GOOGLE", "made-up-a", "a@example.com", "Made-up A");
        accounts.signIn("APPLE", "made-up-b", "x1y2z3@privaterelay.appleid.com", "Made-up B");
        jdbc.update("UPDATE account SET created_at = now() - interval '30 days' WHERE subject IN ('made-up-admin', 'made-up-a')");
        long a = account("made-up-a");
        night(a, today.minusDays(2), true);
        night(a, today.minusDays(10), true);
        night(a, today.minusDays(40), true);
        night(account("made-up-b"), today.minusDays(1), false);
        jdbc.update("INSERT INTO assistant_month (account_id, month, messages) VALUES (?, ?, 7)", a, today.withDayOfMonth(1));
    }

    @Test
    void theAdminSeesSignUpsAndUseAsCountsAndDaysOnly() {
        var answer = mvc.get().uri("/admin/pipers").with(as("made-up-admin")).exchange();

        assertThat(answer).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"figures": {"signedUp": 3, "newThisWeek": 1, "practisedThisWeek": 1, "assistantMessagesThisMonth": 7},
                 "allowance": 40, "more": false,
                 "pipers": [
                   {"name": "Made-up B", "email": null, "emailHidden": true, "service": "Apple", "lastPractised": null,
                    "nightsLastFourWeeks": 0, "tunes": 1, "assistantMessages": 0},
                   {"name": "Made-up A", "email": "a@example.com", "emailHidden": false, "service": "Google",
                    "nightsLastFourWeeks": 2, "tunes": 3, "assistantMessages": 7},
                   {"name": "Made-up Admin", "service": "Google", "lastPractised": null, "nightsLastFourWeeks": 0}]}""");
        assertThat(answer).bodyJson().extractingPath("$.pipers[1].lastPractised").isEqualTo(today.minusDays(2).toString());
        // Never what a piper has or played.
        assertThat(answer).bodyJson().asString().doesNotContain("Secret Reel");
    }

    @Test
    void sixRowsFirstThenAllAndTheDemoAccountIsLeftOut() {
        for (int i = 0; i < 6; i++) {
            accounts.signIn("GOOGLE", "made-up-more-" + i, "more" + i + "@example.com", "Made-up More " + i);
        }
        assertThat(mvc.get().uri("/admin/pipers").with(as("made-up-admin")).exchange()).bodyJson()
                .extractingPath("$.more").isEqualTo(true);
        assertThat(mvc.get().uri("/admin/pipers?all=true").with(as("made-up-admin")).exchange()).bodyJson()
                .extractingPath("$.pipers.length()").isEqualTo(9);
    }

    @Test
    void anyoneElseIsRefused() {
        assertThat(mvc.get().uri("/admin/pipers").with(as("made-up-a")).exchange()).hasStatus(HttpStatus.FORBIDDEN);
    }
}
