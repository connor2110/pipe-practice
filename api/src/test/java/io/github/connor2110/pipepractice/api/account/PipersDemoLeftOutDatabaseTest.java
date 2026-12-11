package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import io.github.connor2110.pipepractice.api.DatabaseTest;
import io.github.connor2110.pipepractice.api.Tables;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The demo account (BIRL_DEMO_ACCOUNTS) isn't a piper's: it's left out of the Admin tab's figures and
 * table (builder note 57). The demo here is account 900002, set by hand: the tests share one database, so
 * account numbers from sign-in depend on the tests before. All data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret",
    "BIRL_ADMIN_ACCOUNTS=1", "BIRL_ADMIN_PIPERS=true", "BIRL_DEMO_ACCOUNTS=900002"})
class PipersDemoLeftOutDatabaseTest {

    private static final ClientRegistration GOOGLE = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId("made-up-client").clientSecret("made-up-secret").build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Accounts accounts;

    @Test
    void theDemoAccountIsntCounted() {
        Tables.empty(jdbc);
        accounts.signIn("GOOGLE", "made-up-admin", "admin@example.com", "Made-up Admin");
        jdbc.update("INSERT INTO account (id, provider, subject, email, name) VALUES "
                + "(900002, 'GOOGLE', 'made-up-demo', 'demo@example.com', 'Made-up Demo')");
        accounts.signIn("GOOGLE", "made-up-a", "a@example.com", "Made-up A");

        var answer = mvc.get().uri("/admin/pipers")
                .with(oidcLogin().clientRegistration(GOOGLE).idToken(token -> token.subject("made-up-admin"))).exchange();

        assertThat(answer).bodyJson().extractingPath("$.figures.signedUp").isEqualTo(2);
        assertThat(answer).bodyJson().asString().doesNotContain("Made-up Demo");
    }
}
