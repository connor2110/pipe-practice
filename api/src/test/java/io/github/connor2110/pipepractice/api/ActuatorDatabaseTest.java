package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The app's timings (builder note 51, C): kept, but never on the public port. The management port
 * (8081) is reached only from the server itself; CI's production-stack job checks that through
 * Caddy and nginx, and that the server's metrics script can read it.
 */
@DatabaseTest
class ActuatorDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MeterRegistry meters;

    @Test
    void thePublicPortDoesntServeTheTimings() {
        for (String path : new String[] {"/actuator", "/actuator/metrics", "/actuator/health", "/actuator/env"}) {
            assertThat(mvc.get().uri(path).exchange()).as(path).hasStatus(HttpStatus.NOT_FOUND);
        }
    }

    @Test
    void endpointsAndTheDatabasePoolAreTimed() {
        assertThat(mvc.post().uri("/sessions/recommend").contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\": \"2026-12-05\"}").exchange().getResponse().getStatus()).isLessThan(500);

        assertThat(meters.find("http.server.requests").tag("uri", "/sessions/recommend").timer()).isNotNull();
        assertThat(meters.find("hikaricp.connections").gauge()).isNotNull();
    }
}
