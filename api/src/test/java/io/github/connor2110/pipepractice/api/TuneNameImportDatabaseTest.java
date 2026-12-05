package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * The tune-name catalogue loaded from a file outside the repository when the API starts, into
 * PostgreSQL, then suggested while a name is typed. The names are made up.
 */
@DatabaseTest
class TuneNameImportDatabaseTest {

    private static final Path FILE = file("""
            name,type
            Made-up Farewell to Nowhere,MARCH_4_4
            "Made-up Gathering, The",MARCH_12_8
            Made-up Hymn,HYMN
            """);

    @DynamicPropertySource
    static void tuneNames(DynamicPropertyRegistry registry) {
        registry.add("birl.tune-names.file", FILE::toString);
    }

    private static Path file(String text) {
        try {
            Path file = Files.createTempFile("tune-names", ".csv");
            Files.writeString(file, text, StandardCharsets.UTF_8);
            file.toFile().deleteOnExit();
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationRunner tuneNameImport;

    @Test
    void namesFromTheFileAreSuggestedAndLoadingAgainAddsNothing() throws Exception {
        assertThat(mvc.get().uri("/tune-names").param("search", "made-up").exchange()).bodyJson().isStrictlyEqualTo("""
                [{"name": "Made-up Farewell to Nowhere", "type": "MARCH_4_4"},
                 {"name": "Made-up Gathering, The", "type": "MARCH_12_8"}]
                """);

        tuneNameImport.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tune_name WHERE name LIKE 'Made-up%'", Integer.class))
                .isEqualTo(2);
    }
}
