package io.github.connor2110.pipepractice.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** The REST API over the recommendation engine. The OpenAPI docs are at /docs. */
@SpringBootApplication
public class PipePracticeApplication {

    public static void main(String[] args) {
        SpringApplication.run(PipePracticeApplication.class, args);
    }
}
