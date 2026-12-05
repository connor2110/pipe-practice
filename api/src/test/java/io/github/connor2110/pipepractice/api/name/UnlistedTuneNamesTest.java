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

    @Test
    void spellingsOfOneTuneShareALooseKey() {
        assertThat(UnlistedTuneNames.looseKey("The Made-up 79th’s Farewell"))
                .isEqualTo(UnlistedTuneNames.looseKey("Made-up 79th Farewell, The"))
                .isEqualTo(UnlistedTuneNames.looseKey("made up 79th farewell"))
                .isEqualTo("madeup79thfarewell");
        assertThat(UnlistedTuneNames.looseKey("Made-up Reel")).isNotEqualTo(UnlistedTuneNames.looseKey("Made-up Reels"));
    }
}
