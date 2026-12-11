package io.github.connor2110.pipepractice.api.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * A piper's own spelling wins when only a leading "The" differs from the catalogue's (Connor,
 * 10 Dec 2026; builder note 44). Anything more is still the catalogue's. All names are made up.
 */
class SpellingTest {

    @Test
    void onlyALeadingTheAddedOrMissingKeepsThePipersSpelling() {
        assertThat(Proposals.spelling("The Made-up Curlew", "Made-up Curlew")).isEqualTo("The Made-up Curlew");
        assertThat(Proposals.spelling("Made-up Sheepwife", "The Made-up Sheepwife")).isEqualTo("Made-up Sheepwife");
        assertThat(Proposals.spelling("the made-up curlew", "Made-up Curlew")).isEqualTo("the made-up curlew");
        assertThat(Proposals.spelling("  The Made-up Curlew ", "Made-up Curlew")).isEqualTo("The Made-up Curlew");
    }

    @Test
    void anythingMoreIsTheCataloguesSpelling() {
        // Capitals alone, a misspelling, or a shortened name: the catalogue corrects them.
        assertThat(Proposals.spelling("made-up geese in the bog", "Made-up Geese In the Bog")).isEqualTo("Made-up Geese In the Bog");
        assertThat(Proposals.spelling("The Made-up Curlw", "Made-up Curlew")).isEqualTo("Made-up Curlew");
        assertThat(Proposals.spelling("Made-up Brae", "The Made-up Braes of Glen")).isEqualTo("The Made-up Braes of Glen");
        assertThat(Proposals.spelling("The Made-up Curlew", "The Made-up Curlew")).isEqualTo("The Made-up Curlew");
    }
}
