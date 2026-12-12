package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import io.github.connor2110.pipepractice.api.account.AccountData;
import io.github.connor2110.pipepractice.api.account.Accounts;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Send Feedback (builder note 63): a signed-in piper sends a few words; the admin reads what's
 * unread, newest first, across pipers, and marks each done. All data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret",
    "BIRL_ADMIN_ACCOUNTS=1", "BIRL_FEEDBACK=true"})
class FeedbackDatabaseTest {

    private static final ClientRegistration GOOGLE = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId("made-up-client").clientSecret("made-up-secret").build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Accounts accounts;

    @Autowired
    private AccountData accountData;

    private static RequestPostProcessor as(String subject) {
        return oidcLogin().clientRegistration(GOOGLE).idToken(token -> token.subject(subject));
    }

    @BeforeEach
    void pipers() {
        Tables.empty(jdbc);
        // The first to sign in is account 1: the admin here.
        accounts.signIn("GOOGLE", "made-up-admin", "admin@example.com", "Made-up Admin");
        accounts.signIn("GOOGLE", "made-up-a", "a@example.com", "Made-up A");
    }

    private MvcTestResult send(String subject, String json) {
        return mvc.post().uri("/feedback").with(as(subject)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json).exchange();
    }

    @Test
    void aPiperSendsFeedbackAndTheAdminReadsItNewestFirstThenMarksItDone() {
        assertThat(send("made-up-a", "{\"words\": \"  The rests are great.  \", \"appVersion\": \"0.1.0\"}"))
                .hasStatus(HttpStatus.CREATED);
        assertThat(send("made-up-a", "{\"words\": \"<b>Not bold</b>\"}")).hasStatus(HttpStatus.CREATED);

        var list = mvc.get().uri("/admin/feedback").with(as("made-up-admin")).exchange();
        assertThat(list).bodyJson().isLenientlyEqualTo("""
                {"unread": 2, "feedback": [
                  {"name": "Made-up A", "email": "a@example.com", "appVersion": null, "words": "<b>Not bold</b>"},
                  {"name": "Made-up A", "email": "a@example.com", "appVersion": "0.1.0", "words": "The rests are great."}]}""");

        long first = jdbc.queryForObject("SELECT id FROM feedback WHERE words LIKE 'The rests%'", Long.class);
        assertThat(mvc.post().uri("/admin/feedback/" + first + "/done").with(as("made-up-admin")).with(csrf()).exchange())
                .hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri("/admin/feedback").with(as("made-up-admin")).exchange()).bodyJson()
                .extractingPath("$.unread").isEqualTo(1);
        // Kept, marked read.
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback WHERE read_at IS NOT NULL", Integer.class)).isEqualTo(1);
        assertThat(mvc.post().uri("/admin/feedback/999999/done").with(as("made-up-admin")).with(csrf()).exchange())
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void emptyOrTooLongIsRefusedAndTheSixthInADayToo() {
        assertThat(send("made-up-a", "{\"words\": \"   \"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send("made-up-a", "{\"words\": \"" + "a".repeat(2001) + "\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send("made-up-a", "{\"words\": \"  " + "a".repeat(2000) + "  \"}")).hasStatus(HttpStatus.CREATED);
        for (int i = 0; i < 4; i++) {
            assertThat(send("made-up-a", "{\"words\": \"Note " + i + "\"}")).hasStatus(HttpStatus.CREATED);
        }
        assertThat(send("made-up-a", "{\"words\": \"One more\"}")).hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .bodyJson().extractingPath("$.detail").isEqualTo("That's 5 today. Send more tomorrow.");
        // Another piper's day is their own.
        assertThat(send("made-up-admin", "{\"words\": \"Mine\"}")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void onlyTheAdminReadsItAndSignedOutNoOneSendsIt() {
        send("made-up-a", "{\"words\": \"Hello\"}");
        long id = jdbc.queryForObject("SELECT id FROM feedback", Long.class);
        assertThat(mvc.get().uri("/admin/feedback").with(as("made-up-a")).exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/admin/feedback/" + id + "/done").with(as("made-up-a")).with(csrf()).exchange())
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/feedback").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"words\": \"Anonymous\"}").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(jdbc.queryForList("SELECT words FROM feedback", String.class)).containsExactly("Hello");
    }

    @Test
    void theAppIsToldItsOn() {
        assertThat(mvc.get().uri("/account").with(as("made-up-a")).exchange()).bodyJson()
                .extractingPath("$.feedback").isEqualTo(true);
    }

    @Test
    void feedbackIsInTheDataDownloadAndGoesWithTheAccount() {
        send("made-up-a", "{\"words\": \"Kept with my account\"}");
        long a = jdbc.queryForObject("SELECT id FROM account WHERE subject = 'made-up-a'", Long.class);
        assertThat(mvc.get().uri("/account/data").with(as("made-up-a")).exchange()).bodyJson()
                .extractingPath("$.feedback[0].words").isEqualTo("Kept with my account");

        accountData.delete(a);
        assertThat(jdbc.queryForList("SELECT words FROM feedback", String.class)).isEqualTo(List.of());
    }
}
