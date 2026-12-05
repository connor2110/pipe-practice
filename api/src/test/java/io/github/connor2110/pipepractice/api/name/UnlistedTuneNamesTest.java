package io.github.connor2110.pipepractice.api.name;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** One name however it's typed. The names are made up. */
class UnlistedTuneNamesTest {

    @Test
    void caseSpacesAndCurlyApostrophesDontMakeANewName() {
        assertThat(UnlistedTuneNames.key("  The  Made-up’s   Farewell ")).isEqualTo("the made-up's farewell");
        assertThat(UnlistedTuneNames.key("the made-up`s farewell")).isEqualTo("the made-up's farewell");
        assertThat(UnlistedTuneNames.key("The Made-up‘s Farewell")).isEqualTo("the made-up's farewell");
    }
}
