package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import io.github.connor2110.pipepractice.api.DatabaseTest;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * The admin's jobs (Admins): the review of tune names pipers added, and the tune lists they
 * shared, for the account set as admin (account 1 here) and nobody else. All data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret",
    "BIRL_ADMIN_ACCOUNTS=1"})
class AdminsDatabaseTest {

    private static final ClientRegistration GOOGLE = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId("made-up-client").clientSecret("made-up-secret").build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Accounts accounts;

    @BeforeEach
    void twoPipers() {
        // The data first: an account's cascade can't remove a tune a set still holds (RESTRICT).
        jdbc.execute("TRUNCATE played_tune, played_item, practice_session, plan_block, session_plan, fixed_set_tune, fixed_set, tune, "
                + "shared_tune_list, unlisted_tune_name, tune_name RESTART IDENTITY CASCADE");
        jdbc.update("DELETE FROM account WHERE id <> 1");
        jdbc.update("INSERT INTO account (id) VALUES (1) ON CONFLICT (id) DO NOTHING");
        jdbc.update("UPDATE account SET provider = NULL, subject = NULL, email = NULL, name = NULL WHERE id = 1");
        // The first to sign in takes account 1: the admin here.
        accounts.signIn("GOOGLE", "made-up-admin", "admin@example.com", "Made-up Admin");
        accounts.signIn("GOOGLE", "made-up-piper", "piper@example.com", "Made-up Piper");
        long piper = jdbc.queryForObject("SELECT id FROM account WHERE subject = 'made-up-piper'", Long.class);
        jdbc.update("INSERT INTO shared_tune_list (account_id, file_name, text, reply, proposals) VALUES (?, 'tunes.txt', "
                + "'Made-up Reel', 'I found 1 tune.', '[]')", piper);
    }

    private static RequestPostProcessor as(String subject) {
        return oidcLogin().clientRegistration(GOOGLE).idToken(token -> token.subject(subject));
    }

    @Test
    void theAdminHasTheReviewAndTheSharedLists() {
        assertThat(mvc.get().uri("/account").with(as("made-up-admin")).exchange()).bodyJson()
                .extractingPath("$.admin").isEqualTo(true);
        assertThat(mvc.get().uri("/tune-names/unlisted").with(as("made-up-admin")).exchange()).hasStatusOk();
        assertThat(mvc.get().uri("/tune-names/reviewed.csv").with(as("made-up-admin")).exchange()).hasStatusOk();
        assertThat(mvc.post().uri("/tune-names").with(as("made-up-admin")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Made-up Reel\", \"type\": \"REEL\"}").exchange()).hasStatus(HttpStatus.CREATED);

        var lists = mvc.get().uri("/admin/shared-lists").with(as("made-up-admin")).exchange();
        assertThat(lists).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                [{"fileName": "tunes.txt", "pdf": false, "text": "Made-up Reel", "reply": "I found 1 tune."}]""");
        long id = jdbc.queryForObject("SELECT id FROM shared_tune_list", Long.class);
        var file = mvc.get().uri("/admin/shared-lists/" + id + "/file").with(as("made-up-admin")).exchange();
        assertThat(file).hasStatusOk();
        assertThat(file.getResponse().getHeader("Content-Disposition")).contains("tunes.txt.txt");
    }

    @Test
    void anyoneElseIsRefusedAndIsNotShownTheirOwnAsAdmin() {
        assertThat(mvc.get().uri("/account").with(as("made-up-piper")).exchange()).bodyJson()
                .extractingPath("$.admin").isEqualTo(false);
        assertThat(mvc.get().uri("/tune-names/unlisted").with(as("made-up-piper")).exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/tune-names/reviewed.csv").with(as("made-up-piper")).exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/tune-names").with(as("made-up-piper")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Made-up Reel\", \"type\": \"REEL\"}").exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.delete().uri("/tune-names/unlisted").with(as("made-up-piper")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Made-up Reel\", \"type\": \"REEL\"}").exchange())
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri("/admin/shared-lists").with(as("made-up-piper")).exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tune_name WHERE name = 'Made-up Reel'", Integer.class)).isZero();
        // Searching the catalogue, while adding a tune, is still every piper's.
        assertThat(mvc.get().uri("/tune-names").param("search", "reel").with(as("made-up-piper")).exchange()).hasStatusOk();
    }
}
