package io.github.connor2110.pipepractice.api.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * The assistant cards' title case (builder note 62; drone's review of #185). The cases are the web
 * app's own (web/src/titleCase.test.ts), so the two copies of the rule stay in step: change one,
 * change both.
 */
class TitleCaseTest {

    @Test
    void aCapitalOnEachWordButNotTheSmallJoiningWordsUnlessFirstOrLast() {
        assertThat(PiperChanges.titleCase("usual lengths by type")).isEqualTo("Usual Lengths by Type");
        assertThat(PiperChanges.titleCase("rest between items")).isEqualTo("Rest Between Items");
        assertThat(PiperChanges.titleCase("dates to be ready for")).isEqualTo("Dates to Be Ready For");
        assertThat(PiperChanges.titleCase("the assistant said")).isEqualTo("The Assistant Said");
        assertThat(PiperChanges.titleCase("add a tune")).isEqualTo("Add a Tune");
        assertThat(PiperChanges.titleCase("send a calendar")).isEqualTo("Send a Calendar");
    }

    @Test
    void aWordAlreadyCapitalisedAFigureOrAnApostropheIsLeftAlone() {
        assertThat(PiperChanges.titleCase("3/4s, 6/8s, MSRs and a piobaireachd")).isEqualTo("3/4s, 6/8s, MSRs and a Piobaireachd");
        assertThat(PiperChanges.titleCase("what's new")).isEqualTo("What's New");
        assertThat(PiperChanges.titleCase("new in Birl")).isEqualTo("New in Birl");
        assertThat(PiperChanges.titleCase("usual length of a 2/4 march")).isEqualTo("Usual Length of a 2/4 March");
        assertThat(PiperChanges.titleCase("MSR")).isEqualTo("MSR");
    }
}
