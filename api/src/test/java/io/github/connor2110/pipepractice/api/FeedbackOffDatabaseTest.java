package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Send Feedback is off unless BIRL_FEEDBACK is set (builder note 63; drone's review of #187): it keeps
 * something new about a piper, so it waits for the privacy notice. Off, it's as if it weren't there,
 * and the app is told not to show it.
 */
@DatabaseTest
@TestPropertySource(properties = "BIRL_ADMIN_ACCOUNTS=1")
class FeedbackOffDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void offItIsNotFoundAndNothingIsKept() {
        Tables.empty(jdbc);
        assertThat(mvc.post().uri("/feedback").contentType(MediaType.APPLICATION_JSON).content("{\"words\": \"Hello\"}")
                .exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/admin/feedback").exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/admin/feedback/1/done").exchange()).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM feedback", Integer.class)).isZero();
        assertThat(mvc.get().uri("/account").exchange()).bodyJson().extractingPath("$.feedback").isEqualTo(false);
    }
}
