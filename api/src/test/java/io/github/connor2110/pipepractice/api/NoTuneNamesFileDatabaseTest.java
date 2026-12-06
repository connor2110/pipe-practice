package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

/**
 * The server's compose file passes BIRL_TUNE_NAMES_FILE through empty when there's no catalogue:
 * the API starts as usual, with no import, rather than failing to read a file called "".
 */
@DatabaseTest
@TestPropertySource(properties = "BIRL_TUNE_NAMES_FILE=")
class NoTuneNamesFileDatabaseTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void anEmptySettingMeansNoImport() {
        assertThat(context.containsBean("tuneNameImport")).isFalse();
    }
}
