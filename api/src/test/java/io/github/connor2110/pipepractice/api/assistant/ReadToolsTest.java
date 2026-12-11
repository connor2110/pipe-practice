package io.github.connor2110.pipepractice.api.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.connor2110.pipepractice.api.name.TuneNames;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The look-up tools' own work: what they return to Claude, and their limits. Made-up names. */
class ReadToolsTest {

    private final ReadTools tools = new ReadTools();

    @Test
    void findInCatalogueGivesEachNameItsMatchesOrElseItsNearMatchesAndAtMostAHundredNames() {
        TuneNames names = mock(TuneNames.class);
        when(names.search("made-up reel", 5)).thenReturn(List.of(new TuneNames.Suggestion("Made-up Reel", TuneType.REEL)));
        when(names.search("made-up jgi", 5)).thenReturn(List.of());
        when(names.near("made-up jgi", 3)).thenReturn(List.of(new TuneNames.Suggestion("Made-up Jig", TuneType.JIG_6_8)));
        when(names.search("nothing like it", 5)).thenReturn(List.of());
        when(names.near("nothing like it", 3)).thenReturn(List.of());
        AssistantTool find = tools.findInCatalogue(names);

        assertThat(find.definition().name()).isEqualTo("find_in_catalogue");
        // Near matches only when nothing matches outright: a misspelling is offered its catalogue name.
        assertThat(find.run(Map.of("names", List.of("made-up reel", "made-up jgi", "nothing like it")))).isEqualTo(List.of(
                Map.of("name", "made-up reel", "matches", List.of(Map.of("name", "Made-up Reel", "type", "REEL"))),
                Map.of("name", "made-up jgi", "matches", List.of(),
                        "nearMatches", List.of(Map.of("name", "Made-up Jig", "type", "JIG_6_8"))),
                Map.of("name", "nothing like it", "matches", List.of(), "nearMatches", List.of())));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> find.run(Map.of("names", Collections.nCopies(101, "a name"))))
                .withMessage("At most 100 names at a time");
    }

    @Test
    void listTuneTypesGivesEveryTypesCodeAndName() {
        @SuppressWarnings("unchecked")
        List<Map<String, String>> types = (List<Map<String, String>>) tools.listTuneTypes().run(Map.of());

        assertThat(types).hasSize(TuneType.values().length);
        assertThat(types).contains(Map.of("type", "MARCH_6_8", "name", "6/8 march"), Map.of("type", "PIOBAIREACHD", "name", "piobaireachd"));
    }
}
