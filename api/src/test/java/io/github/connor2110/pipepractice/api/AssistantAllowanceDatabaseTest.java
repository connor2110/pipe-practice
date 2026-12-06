package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.ObjectMappers;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.models.messages.Message;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The monthly allowance (DESIGN.md, "The message bar" and "Limits and things going wrong"), here
 * two messages a month, with Claude stood in for. All data is made up.
 */
@DatabaseTest
@TestPropertySource(properties = "BIRL_ASSISTANT_MONTHLY_MESSAGES=2")
class AssistantAllowanceDatabaseTest {

    static final AtomicInteger CALLS = new AtomicInteger();
    static final AtomicBoolean DOWN = new AtomicBoolean();

    @TestConfiguration
    static class StandIn {
        @Bean
        @Primary
        AssistantModel standInClaude() {
            return params -> {
                CALLS.incrementAndGet();
                if (DOWN.get()) {
                    throw new AnthropicIoException("Made-up network failure", new java.io.IOException("made up"));
                }
                try {
                    return ObjectMappers.jsonMapper().readValue("""
                            {"id": "msg_made_up", "type": "message", "role": "assistant", "model": "claude-sonnet-5-5",
                             "content": [{"type": "text", "text": "Hello."}], "stop_reason": "end_turn",
                             "stop_sequence": null, "usage": {"input_tokens": 100, "output_tokens": 10}}
                            """, Message.class);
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

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
        CALLS.set(0);
        DOWN.set(false);
    }

    private MvcTestResult send(String json) {
        return mvc.post().uri("/assistant/messages").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private MvcTestResult hello() {
        return send("{\"history\": [], \"message\": \"Hello\"}");
    }

    private static String nextMonth() {
        return LocalDate.now(ZoneId.of("Europe/London")).withDayOfMonth(1).plusMonths(1).toString();
    }

    @Test
    void eachMessageTakesOneAndSaysWhatsLeftUntilTheMonthIsUsedUp() {
        assertThat(mvc.get().uri("/assistant").exchange()).bodyJson().isLenientlyEqualTo("""
                {"enabled": true, "allowance": {"used": 0, "limit": 2, "left": 2, "startsAgain": "%s"}}
                """.formatted(nextMonth()));

        assertThat(hello()).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"text": "Hello.", "allowance": {"used": 1, "left": 1}}""");
        assertThat(hello()).hasStatusOk().bodyJson().isLenientlyEqualTo("{\"allowance\": {\"used\": 2, \"left\": 0}}");

        String day = LocalDate.parse(nextMonth()).format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK));
        assertThat(hello()).hasStatus(HttpStatus.TOO_MANY_REQUESTS).bodyJson().extractingPath("$.detail")
                .isEqualTo("You've used this month's 2 messages. They start again on " + day + ".");
        assertThat(CALLS.get()).isEqualTo(2);
        // What it cost is kept with the count.
        assertThat(jdbc.queryForList("SELECT messages || ' ' || input_tokens || ' ' || output_tokens FROM assistant_month",
                String.class)).containsExactly("2 200 20");
    }

    @Test
    void aMessageThatNeverReachedClaudeIsGivenBackAndSaysNothingWasChanged() {
        DOWN.set(true);

        assertThat(hello()).hasStatus(HttpStatus.SERVICE_UNAVAILABLE).bodyJson().extractingPath("$.detail")
                .isEqualTo("The assistant can't be reached just now. Nothing was changed. Try again in a minute.");
        assertThat(mvc.get().uri("/assistant").exchange()).bodyJson().extractingPath("$.allowance.used").isEqualTo(0);
    }

    @Test
    void aFileBirlCannotReadCostsNothing() {
        assertThat(send("{\"history\": [], \"message\": \"Add these\", \"file\": {\"name\": \"tunes.pages\", \"data\": \"bWFkZSB1cA==\"}}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(CALLS.get()).isZero();
        assertThat(mvc.get().uri("/assistant").exchange()).bodyJson().extractingPath("$.allowance.used").isEqualTo(0);
    }

    @Test
    void theCountsAreInTheDataDownload() {
        hello();

        assertThat(mvc.get().uri("/account/data").exchange()).bodyJson().extractingPath("$.assistantMonths[0].messages")
                .isEqualTo(1);
    }
}
