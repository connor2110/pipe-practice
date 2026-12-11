package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.api.assistant.Proposals;
import io.github.connor2110.pipepractice.api.name.TuneNames;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The catalogue's near matches (V20, trigram similarity), which the assistant is offered for a
 * name it can't find as written; and a proposal with a placeholder name, refused. Builder note 29.
 * All names are made up.
 */
@DatabaseTest
class TuneNamesNearDatabaseTest {

    @Autowired
    private TuneNames names;

    @Autowired
    private Proposals proposals;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void aCatalogue() {
        Tables.empty(jdbc);
        jdbc.update("INSERT INTO tune_name (name, type) VALUES ('The Glenvarrow Ferryman', 'REEL'), "
                + "('Lady Isobel Crannach of Dunmore', 'STRATHSPEY'), ('The Ferry Inn', 'JIG_6_8'), ('Glenvarrow Castle', 'MARCH_2_4')");
    }

    @Test
    void aMisspellingIsOfferedTheCatalogueNameMostAlikeFirst() {
        assertThat(names.search("glenvarrow feryman", 5)).isEmpty();
        List<TuneNames.Suggestion> near = names.near("Glenvarrow Feryman", 3);

        assertThat(near).isNotEmpty();
        assertThat(near.getFirst().name()).isEqualTo("The Glenvarrow Ferryman");
    }

    @Test
    void aNameLikeNothingInTheCatalogueHasNoNearMatches() {
        assertThat(names.near("Completely Different Hornpipe", 3)).isEmpty();
        assertThat(names.near("ab", 3)).isEmpty();
    }

    @Test
    void aProposalWithAPlaceholderNameIsRefusedSoThePiperNeverSeesIt() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> proposals.proposeTunes(List.of(new Proposals.Read("x", "UNKNOWN", false),
                        new Proposals.Read("Made-up Reel", "REEL", true))))
                .withMessageContaining("\"x\" isn't a tune name");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM assistant_proposal", Integer.class)).isZero();
    }
}
