package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.Message;
import io.github.connor2110.pipepractice.api.assistant.AssistantModel;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** An allowance of 0 messages a month switches the assistant off, key or no key. */
@DatabaseTest
@TestPropertySource(properties = "BIRL_ASSISTANT_MONTHLY_MESSAGES=0")
class AssistantNoAllowanceDatabaseTest {

    static final AtomicInteger CALLS = new AtomicInteger();

    @TestConfiguration
    static class StandIn {
        @Bean
        @Primary
        AssistantModel standInClaude() {
            return params -> {
                CALLS.incrementAndGet();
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

    @Test
    void itIsOff() {
        assertThat(mvc.get().uri("/assistant").exchange()).bodyJson().extractingPath("$.enabled").isEqualTo(false);
        assertThat(mvc.post().uri("/assistant/messages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"history\": [], \"message\": \"Hello\"}").exchange()).hasStatus(HttpStatus.CONFLICT);
        assertThat(CALLS.get()).isZero();
    }
}
