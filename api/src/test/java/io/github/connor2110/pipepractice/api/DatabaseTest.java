package io.github.connor2110.pipepractice.api;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * The whole app against a real PostgreSQL in Docker (Testcontainers). Skipped where Docker isn't
 * available, such as the Surface; GitHub's CI runs them. Each context's pool is kept small, so
 * the many kept contexts don't run the shared database out of connections.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
// A small pool each: the tests make a few connections at a time, and every kept context holds one.
@SpringBootTest(properties = "spring.datasource.hikari.maximum-pool-size=4")
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@ImportTestcontainers(PostgresContainer.class)
public @interface DatabaseTest {
}
