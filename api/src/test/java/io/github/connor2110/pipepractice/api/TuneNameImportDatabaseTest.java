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
 * PostgreSQL, then suggested while a name is typed. The names are made up, and start with a word
 * no other test uses: the tests share one database, and the import runs before any test empties it.
 */
@DatabaseTest
class TuneNameImportDatabaseTest {

    private static final Path FILE = file("""
            name,type
            Importfile Farewell to Nowhere,MARCH_4_4
            "Importfile Gathering, The",MARCH_12_8
            Importfile Hymn,HYMN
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
        assertThat(mvc.get().uri("/tune-names").param("search", "importfile").exchange()).bodyJson().isStrictlyEqualTo("""
                [{"name": "Importfile Farewell to Nowhere", "type": "MARCH_4_4"},
                 {"name": "Importfile Gathering, The", "type": "MARCH_12_8"}]
                """);

        tuneNameImport.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM tune_name WHERE name LIKE 'Importfile%' AND NOT from_review",
                Integer.class))
                .isEqualTo(2);
    }

    @Test
    void namesImportedBeforeThatTheFileNoLongerHasGoButReviewedOnesStay() throws Exception {
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('Importfile_Old_Spelling', 'REEL')");
        jdbc.update("INSERT INTO tune_name (name, type, from_review) VALUES ('Importfile Approved', 'JIG_6_8', TRUE)");

        tuneNameImport.run(new DefaultApplicationArguments());

        assertThat(jdbc.queryForList("SELECT name FROM tune_name WHERE name LIKE 'Importfile%' ORDER BY name", String.class))
                .containsExactly("Importfile Approved", "Importfile Farewell to Nowhere", "Importfile Gathering, The");
        // This class's other test searches these names strictly, in whatever order they run.
        jdbc.update("DELETE FROM tune_name WHERE name = 'Importfile Approved'");
    }
}
