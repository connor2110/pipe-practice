package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * With no API key the assistant is off, and says so; the rest of the app is untouched. The key is
 * blanked here, so a real one on the machine running the tests doesn't switch it on.
 */
@DatabaseTest
@TestPropertySource(properties = "ANTHROPIC_API_KEY=")
class AssistantOffDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void withNoKeyTheAssistantIsOff() {
        assertThat(mvc.get().uri("/assistant").exchange()).bodyJson().extractingPath("$.enabled").isEqualTo(false);
        assertThat(mvc.post().uri("/assistant/messages").contentType(MediaType.APPLICATION_JSON)
                .content("{\"history\": [], \"message\": \"Hi\"}").exchange())
                .hasStatus(HttpStatus.CONFLICT).bodyJson().extractingPath("$.detail")
                .isEqualTo("The assistant isn't switched on here");
        assertThat(mvc.get().uri("/tune-types").exchange()).hasStatusOk();
    }
}
