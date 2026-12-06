package io.github.connor2110.pipepractice.api;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /health}: 200 once the API is up and can reach the database. Compose waits for it
 * before starting the web container, so the app's first page doesn't meet a 502 (builder notes,
 * section 12).
 */
@RestController
class HealthController {

    private final JdbcTemplate jdbc;

    HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/health")
    ResponseEntity<String> health() {
        jdbc.queryForObject("SELECT 1", Integer.class);
        return ResponseEntity.ok("ok");
    }
}
