package io.github.connor2110.pipepractice.api;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One PostgreSQL 18 container, shared by every database test, which Spring connects to. Each test
 * class with its own settings or stand-ins is its own Spring context, kept (up to 32) with its own
 * connection pool, so the container allows more connections than PostgreSQL's 100.
 */
interface PostgresContainer {

    @ServiceConnection
    PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18").withCommand("postgres", "-c", "max_connections=400");
}
