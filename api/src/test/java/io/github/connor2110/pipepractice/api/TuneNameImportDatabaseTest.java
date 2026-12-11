package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

    @Test
    void aTypeTheReviewSetsInsteadWinsOverTheFileAndLoadingAgainDoesntBringTheOldOneBack() throws Exception {
        // Connor, 11 Dec 2026: "If someone changes the type on review screen then that should win".
        try {
            assertThat(mvc.post().uri("/tune-names").contentType(MediaType.APPLICATION_JSON).content("""
                    {"name": "The Importfile Farewell to Nowhere", "type": "MARCH_2_4", "instead": true}""").exchange())
                    .hasStatus(HttpStatus.CREATED);
            assertThat(types("%Farewell to Nowhere")).containsExactly("The Importfile Farewell to Nowhere MARCH_2_4");

            tuneNameImport.run(new DefaultApplicationArguments());
            assertThat(types("%Farewell to Nowhere")).containsExactly("The Importfile Farewell to Nowhere MARCH_2_4");

            // Without "instead", another type is added beside the file's: some tunes are under two.
            mvc.post().uri("/tune-names").contentType(MediaType.APPLICATION_JSON).content("""
                    {"name": "Importfile Gathering, The", "type": "REEL"}""").exchange();
            assertThat(types("Importfile Gathering%")).containsExactly("Importfile Gathering, The MARCH_12_8",
                    "Importfile Gathering, The REEL");
        } finally {
            // Left as the file has it, for the other tests (they share the database).
            jdbc.update("DELETE FROM tune_name WHERE name LIKE '%Importfile%' AND from_review");
            tuneNameImport.run(new DefaultApplicationArguments());
        }
    }

    private List<String> types(String like) {
        return jdbc.queryForList("SELECT name || ' ' || type FROM tune_name WHERE name LIKE ? ORDER BY name, type",
                String.class, like);
    }
}

