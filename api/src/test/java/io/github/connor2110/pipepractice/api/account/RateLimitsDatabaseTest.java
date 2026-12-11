package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import io.github.connor2110.pipepractice.api.DatabaseTest;
import io.github.connor2110.pipepractice.api.Tables;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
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
 * The limits through the whole app, signed in as on the server (builder note 51, A), with small
 * figures so the test is quick: 5 a minute a piper, 3 an address. A piper over theirs is told in
 * plain words and another isn't slowed; /health is never limited; without sign-in it's by address;
 * and a second assistant message while the first is being answered is refused without taking from
 * the allowance. All data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = {"GOOGLE_CLIENT_ID=made-up-client", "GOOGLE_CLIENT_SECRET=made-up-secret",
    "birl.rate-limit.per-account=5", "birl.rate-limit.per-address=3"})
class RateLimitsDatabaseTest {

    private static final ClientRegistration GOOGLE = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId("made-up-client").clientSecret("made-up-secret").build();

    /** For the stand-in Claude: the piper's second message, sent while the first is being answered. */
    static volatile MockMvcTester inner;
    static volatile MvcTestResult second;

    @TestConfiguration
    static class StandIn {
        @Bean
        @Primary
        AssistantModel standInClaude() {
            return params -> {
                if (inner != null && second == null) {
                    second = inner.post().uri("/assistant/messages").with(as("made-up-c")).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"history\": [], \"message\": \"And this\"}")
                            .exchange();
                }
                try {
                    return ObjectMappers.jsonMapper().readValue("""
                            {"id": "msg_made_up", "type": "message", "role": "assistant", "model": "claude-sonnet-5-5",
                             "content": [{"type": "text", "text": "Noted."}], "stop_reason": "end_turn",
                             "stop_sequence": null, "usage": {"input_tokens": 10, "output_tokens": 2}}""", Message.class);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            };
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Accounts accounts;

    @BeforeEach
    void threePipers() {
        Tables.empty(jdbc);
        accounts.signIn("GOOGLE", "made-up-a", "a@example.com", "Made-up A");
        accounts.signIn("GOOGLE", "made-up-b", "b@example.com", "Made-up B");
        accounts.signIn("GOOGLE", "made-up-c", "c@example.com", "Made-up C");
    }

    private static RequestPostProcessor as(String subject) {
        return oidcLogin().clientRegistration(GOOGLE).idToken(token -> token.subject(subject));
    }

    @Test
    void aPiperOverTheLimitIsToldAndAnotherIsntSlowed() {
        for (int i = 0; i < 5; i++) {
            assertThat(mvc.get().uri("/tunes").with(as("made-up-a")).exchange()).hasStatusOk();
        }
        MvcTestResult over = mvc.get().uri("/tunes").with(as("made-up-a")).exchange();
        assertThat(over).hasStatus(HttpStatus.TOO_MANY_REQUESTS).bodyJson().extractingPath("$.detail")
                .isEqualTo(RateLimits.TOO_MANY);
        assertThat(over.getResponse().getHeader("Retry-After")).isEqualTo("60");

        assertThat(mvc.get().uri("/tunes").with(as("made-up-b")).exchange()).hasStatusOk();
    }

    @Test
    void theHealthCheckIsNeverLimited() {
        for (int i = 0; i < 20; i++) {
            assertThat(mvc.get().uri("/health").exchange()).hasStatusOk();
        }
    }

    @Test
    void withoutSignInItsByAddressTheSignInStartIncluded() {
        for (int i = 0; i < 3; i++) {
            assertThat(mvc.get().uri("/account").header("X-Forwarded-For", "203.0.113.5").exchange()).hasStatusOk();
        }
        assertThat(mvc.get().uri("/account").header("X-Forwarded-For", "203.0.113.5").exchange())
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(mvc.get().uri("/account").header("X-Forwarded-For", "203.0.113.6").exchange()).hasStatusOk();

        for (int i = 0; i < 3; i++) {
            assertThat(mvc.get().uri("/oauth2/authorization/google").header("X-Forwarded-For", "203.0.113.7").exchange())
                    .hasStatus(HttpStatus.FOUND);
        }
        assertThat(mvc.get().uri("/oauth2/authorization/google").header("X-Forwarded-For", "203.0.113.7").exchange())
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void aSecondAssistantMessageWhileTheFirstIsAnsweredIsRefusedAndCostsNothing() {
        inner = mvc;
        second = null;
        try {
            assertThat(mvc.post().uri("/assistant/messages").with(as("made-up-c")).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"history\": [], \"message\": \"Add a reel\"}")
                    .exchange()).hasStatusOk();
        } finally {
            inner = null;
        }
        assertThat(second).isNotNull();
        assertThat(second).hasStatus(HttpStatus.TOO_MANY_REQUESTS).bodyJson().extractingPath("$.detail")
                .isEqualTo(RateLimits.ASSISTANT_BUSY);
        long piper = jdbc.queryForObject("SELECT id FROM account WHERE subject = 'made-up-c'", Long.class);
        assertThat(jdbc.queryForObject("SELECT sum(messages) FROM assistant_month WHERE account_id = ?", Long.class, piper))
                .as("only the first message counted").isEqualTo(1);
    }
}
