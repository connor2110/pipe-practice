package io.github.connor2110.pipepractice.api;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** One PostgreSQL 18 container, shared by every database test, which Spring connects to. */
interface PostgresContainer {

    @ServiceConnection
    PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18");
}
