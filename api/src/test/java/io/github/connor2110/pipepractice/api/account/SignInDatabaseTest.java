package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import io.github.connor2110.pipepractice.api.DatabaseTest;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * With Google's client set up, pipers sign in (SecurityConfig): nothing but /health and /account
 * without it, each piper's own data once in, changes only with the CSRF token, and accounts found,
 * made or refused as DESIGN.md says. Google itself is stood in for; all data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret"})
class SignInDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Accounts accounts;

    @Autowired
    private SessionRepository<? extends Session> sessions;

    @BeforeEach
    void startEmpty() {
        // The data first: an account's cascade can't remove a tune a set still holds (RESTRICT).
        jdbc.execute("TRUNCATE played_tune, played_item, practice_session, plan_block, session_plan, fixed_set_tune, fixed_set, tune "
                + "RESTART IDENTITY CASCADE");
        jdbc.update("DELETE FROM account WHERE id <> 1");
        // Deleting an account can remove account 1 itself: it comes back, unclaimed.
        jdbc.update("INSERT INTO account (id) VALUES (1) ON CONFLICT (id) DO NOTHING");
        jdbc.update("UPDATE account SET provider = NULL, subject = NULL, email = NULL, name = NULL WHERE id = 1");
    }

    @Test
    void withoutSigningInOnlyHealthAndTheAccountAnswer() {
        assertThat(mvc.get().uri("/tunes").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/settings").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/health").exchange()).hasStatusOk();
        assertThat(mvc.get().uri("/account").exchange()).bodyJson().isLenientlyEqualTo("""
                {"signInRequired": true, "providers": ["google"], "signedIn": false}
                """);
        // Signing in starts with Google.
        var start = mvc.get().uri("/oauth2/authorization/google").exchange();
        assertThat(start).hasStatus(HttpStatus.FOUND);
        assertThat(start.getResponse().getHeader("Location")).startsWith("https://accounts.google.com/");
    }

    @Test
    void googleIsGivenTheReturnAddressUnderApiAsTheServerForwardsIt() {
        // As the web app's nginx passes a request on (web/nginx.conf): https, the domain, and /api.
        var start = mvc.get().uri("/oauth2/authorization/google").header("Host", "usebirl.co.uk")
                .header("X-Forwarded-Proto", "https").header("X-Forwarded-Prefix", "/api").exchange();

        assertThat(start.getResponse().getHeader("Location"))
                .contains("redirect_uri=https://usebirl.co.uk/api/login/oauth2/code/google&");
        // And coming back from Google goes to the app itself, not under /api.
        var back = mvc.get().uri("/login/oauth2/code/google?code=made-up&state=made-up").header("Host", "usebirl.co.uk")
                .header("X-Forwarded-Proto", "https").header("X-Forwarded-Prefix", "/api").exchange();
        assertThat(back.getResponse().getHeader("Location")).isEqualTo("https://usebirl.co.uk/?sign-in=failed");
    }

    @Test
    void aSignInKeptInTheDatabaseIsReadBackOnTheNextRequest() {
        // As on the server: Google's sign-in saved in the piper's session, in the database (V17),
        // and the next request brings only the session's cookie. Reading it back once looped:
        // the session store's transaction asked whose data it was, which read the session again.
        accounts.signIn("GOOGLE", "made-up-1", "first@example.com", "First Piper");
        String id = saved(sessions, new SecurityContextImpl(google("made-up-1", "first@example.com")));
        Cookie cookie = new Cookie("SESSION", Base64.getEncoder().encodeToString(id.getBytes(StandardCharsets.UTF_8)));

        assertThat(mvc.get().uri("/account").cookie(cookie).exchange()).hasStatusOk().bodyJson()
                .extractingPath("$.signedIn").isEqualTo(true);
        assertThat(mvc.get().uri("/tunes").cookie(cookie).exchange()).hasStatusOk();
    }

    @Test
    void eachSignedInPiperSeesTheirOwnAndChangesNeedTheToken() {
        accounts.signIn("GOOGLE", "made-up-1", "first@example.com", "First Piper");
        long second = accounts.signIn("GOOGLE", "made-up-2", "second@example.com", "Second Piper");

        assertThat(mvc.post().uri("/tunes").with(as("made-up-1"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Reel A\", \"type\": \"REEL\"}").exchange())
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.post().uri("/tunes").with(as("made-up-1")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Reel A\", \"type\": \"REEL\"}").exchange())
                .hasStatus(HttpStatus.CREATED);

        assertThat(mvc.get().uri("/tunes").with(as("made-up-1")).exchange())
                .bodyJson().extractingPath("$[*].name").asArray().containsExactly("Reel A");
        assertThat(mvc.get().uri("/tunes").with(as("made-up-2")).exchange())
                .bodyJson().extractingPath("$.length()").isEqualTo(0);
        assertThat(mvc.get().uri("/account").with(as("made-up-2")).exchange())
                .bodyJson().isLenientlyEqualTo("""
                        {"signInRequired": true, "signedIn": true, "provider": "GOOGLE", "email": "second@example.com",
                         "name": "Second Piper", "id": %d}
                        """.formatted(second));
        assertThat(mvc.post().uri("/sign-out").with(as("made-up-2")).with(csrf()).exchange()).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void aSignInWhoseAccountHasGoneIsAskedToSignInAgain() {
        // Signed in, but no account (deleted since): told to sign in again, never a server error.
        assertThat(mvc.get().uri("/tunes").with(as("made-up-gone")).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.post().uri("/tunes").with(as("made-up-gone")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Reel A\", \"type\": \"REEL\"}").exchange())
                .hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tune", Integer.class)).isZero();
    }

    /** A tune, a set of it, a plan using the set, and a night that played it, as this piper. */
    private void practiceAs(String subject, String tune) {
        var added = mvc.post().uri("/tunes").with(as(subject)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"" + tune + "\", \"type\": \"REEL\"}").exchange();
        long tuneId = Long.parseLong(added.getResponse().getHeader("Location").replaceAll(".*/", ""));
        var set = mvc.post().uri("/fixed-sets").with(as(subject)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Set of " + tune + "\", \"tuneIds\": [" + tuneId + "], \"inRotation\": true}").exchange();
        long setId = Long.parseLong(set.getResponse().getHeader("Location").replaceAll(".*/", ""));
        var plan = mvc.post().uri("/session-plans").with(as(subject)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Plan A\", \"blocks\": [{\"kind\": \"FIXED_SET\", \"fixedSetId\": " + setId + "}]}").exchange();
        long planId = Long.parseLong(plan.getResponse().getHeader("Location").replaceAll(".*/", ""));
        assertThat(mvc.post().uri("/sessions").with(as(subject)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"date": "2026-12-05", "lengthMinutes": 30, "sessionPlanId": %d,
                         "items": [{"fixedSetId": %d, "tunes": [{"tuneId": %d, "played": true}]}]}
                        """.formatted(planId, setId, tuneId)).exchange()).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void aPiperCanDownloadEverythingOfTheirsAndNothingOfAnyoneElses() throws Exception {
        accounts.signIn("GOOGLE", "made-up-1", "first@example.com", "First Piper");
        accounts.signIn("GOOGLE", "made-up-2", "second@example.com", "Second Piper");
        practiceAs("made-up-1", "Reel A");
        practiceAs("made-up-2", "Reel B");

        var download = mvc.get().uri("/account/data").with(as("made-up-1")).exchange();

        assertThat(download).hasStatusOk();
        assertThat(download.getResponse().getHeader("Content-Disposition")).startsWith("attachment; filename=\"birl-data-");
        assertThat(download).bodyJson().isLenientlyEqualTo("""
                {"account": {"email": "first@example.com", "provider": "GOOGLE"},
                 "settings": {"usual_minutes": 30},
                 "tunes": [{"name": "Reel A"}],
                 "fixedSets": [{"name": "Set of Reel A"}],
                 "sessionPlans": [{"name": "Plan A", "blocks": [{"kind": "FIXED_SET"}]}],
                 "log": [{"date": "2026-12-05", "items": [{"tunes": [{"played": true}]}]}]}
                """);
        assertThat(download.getResponse().getContentAsString()).doesNotContain("Reel B", "second@example.com");
    }

    @Test
    void deletingTheAccountRemovesEverythingOfItAndEndsTheSignIn() {
        long first = accounts.signIn("GOOGLE", "made-up-1", "first@example.com", "First Piper");
        accounts.signIn("GOOGLE", "made-up-2", "second@example.com", "Second Piper");
        practiceAs("made-up-1", "Reel A");
        practiceAs("made-up-2", "Reel B");

        assertThat(mvc.delete().uri("/account").with(as("made-up-1")).exchange()).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.delete().uri("/account").with(as("made-up-1")).with(csrf()).exchange()).hasStatus(HttpStatus.NO_CONTENT);

        for (String table : new String[] {"tune", "fixed_set", "session_plan", "practice_session", "settings"}) {
            assertThat(jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE account_id = ?", Integer.class, first))
                    .as(table).isZero();
        }
        assertThat(accounts.find(first)).isEmpty();
        // The other piper's is all there, and the deleted piper's sign-in now finds no account.
        assertThat(mvc.get().uri("/tunes").with(as("made-up-2")).exchange()).bodyJson()
                .extractingPath("$[*].name").asArray().containsExactly("Reel B");
        assertThat(mvc.get().uri("/tunes").with(as("made-up-1")).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void theFirstToSignInTakesOverTheFirstAccountAndOthersGetTheirOwn() {
        assertThat(accounts.signIn("GOOGLE", "made-up-1", "first@example.com", "First Piper")).isEqualTo(CurrentAccount.FIRST);
        long second = accounts.signIn("GOOGLE", "made-up-2", "second@example.com", "Second Piper");
        assertThat(second).isNotEqualTo(CurrentAccount.FIRST);
        // Signing in again finds the same account, and brings its email and name up to date.
        assertThat(accounts.signIn("GOOGLE", "made-up-2", "new@example.com", "Second Piper")).isEqualTo(second);
        assertThat(accounts.find(second)).hasValueSatisfying(account -> assertThat(account.email()).isEqualTo("new@example.com"));
        // The same email through the other service is told which to use.
        assertThatExceptionOfType(Accounts.SignedUpTheOtherWay.class)
                .isThrownBy(() -> accounts.signIn("APPLE", "made-up-3", "FIRST@example.com", null))
                .satisfies(refused -> assertThat(refused.provider()).isEqualTo("GOOGLE"));
    }

    @Test
    void comingBackFromGoogleKeepsTheAccountInTheSessionOrSaysWhichServiceToUse() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        SecurityConfig.signedIn(request, response, google("made-up-1", "first@example.com"), accounts);

        assertThat(response.getRedirectedUrl()).isEqualTo("/");
        assertThat(accounts.idOf("GOOGLE", "made-up-1")).contains(CurrentAccount.FIRST);

        accounts.signIn("APPLE", "made-up-apple", "second@example.com", null);
        MockHttpServletRequest refused = new MockHttpServletRequest();
        MockHttpSession session = (MockHttpSession) refused.getSession(true);
        MockHttpServletResponse toTheApp = new MockHttpServletResponse();
        OAuth2AuthenticationToken second = google("made-up-2", "second@example.com");
        SecurityContextHolder.getContext().setAuthentication(second);
        SecurityConfig.signedIn(refused, toTheApp, second, accounts);

        // Not signed in: the session is gone, and so is the sign-in, so nothing carries on as them.
        assertThat(toTheApp.getRedirectedUrl()).isEqualTo("/?sign-in=apple");
        assertThat(session.isInvalid()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(accounts.idOf("GOOGLE", "made-up-2")).isEmpty();
    }

    /** Google's client, as SignInClients sets it up from the test's properties. */
    private static final ClientRegistration GOOGLE = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId("made-up-client").clientSecret("made-up-secret").build();

    /** A new session in the store, holding this sign-in, as Spring Security saves one: its id. */
    private static <S extends Session> String saved(SessionRepository<S> store, SecurityContextImpl context) {
        S session = store.createSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        store.save(session);
        return session.getId();
    }

        /** Signed in with Google as this piper. */
    private static RequestPostProcessor as(String subject) {
        return oidcLogin().clientRegistration(GOOGLE).idToken(token -> token.subject(subject));
    }

    private static OAuth2AuthenticationToken google(String subject, String email) {
        OidcIdToken token = new OidcIdToken("made-up-token", Instant.now(), Instant.now().plusSeconds(60),
                Map.of("sub", subject, "email", email, "name", "A Piper"));
        DefaultOidcUser user = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("OIDC_USER")), token);
        return new OAuth2AuthenticationToken(user, user.getAuthorities(), "google");
    }
}
