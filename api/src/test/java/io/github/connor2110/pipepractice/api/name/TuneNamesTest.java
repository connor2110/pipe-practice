package io.github.connor2110.pipepractice.api.name;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TuneNamesTest {

    @Test
    void typedWildcardsAreLetters() {
        assertThat(TuneNames.escapeLike("50% off_now\\")).isEqualTo("50\\% off\\_now\\\\");
    }

    @Test
    void blankTextSuggestsNothingWithoutAskingTheDatabase() {
        TuneNames names = new TuneNames(null, null, null); // The repository, keys and database are never touched.

        assertThat(names.search("   ", 10)).isEmpty();
        assertThat(names.search(null, 10)).isEmpty();
    }

    @Test
    void textStartingWithTheIsAlsoSearchedWithoutIt() {
        assertThat(TuneNames.withoutThe("the duchess")).contains("duchess");
        assertThat(TuneNames.withoutThe("the ")).isEmpty();
        assertThat(TuneNames.withoutThe("theory reel")).isEmpty();
        assertThat(TuneNames.withoutThe("duchess")).isEmpty();
    }
}
