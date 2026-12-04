package io.github.connor2110.pipepractice.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ItemKindsTest {

    private final Repertoire repertoire = Repertoire.ofTunes(List.of());

    @Test
    void readsEachKindOfItem() {
        assertThat(ItemKinds.parse("msr", repertoire)).isEqualTo(new ItemKind.OfFormat("msr"));
        assertThat(ItemKinds.parse("hornpipe-and-jig", repertoire)).isEqualTo(new ItemKind.OfFormat("hornpipe-and-jig"));
        assertThat(ItemKinds.parse("3/4 march x3", repertoire)).isEqualTo(new ItemKind.OfType(TuneType.MARCH_3_4, 3));
        assertThat(ItemKinds.parse("Piobaireachd", repertoire)).isEqualTo(new ItemKind.OfType(TuneType.PIOBAIREACHD, 1));
        assertThat(ItemKinds.parse("set", repertoire)).isEqualTo(new ItemKind.AnyFixedSet());
        assertThat(ItemKinds.parse("set:medley-1", repertoire)).isEqualTo(new ItemKind.NamedFixedSet("medley-1"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"polka", "3/4 march x0", "x3", "set:"})
    void explainsWhatItCanRead(String text) {
        assertThatIllegalArgumentException().isThrownBy(() -> ItemKinds.parse(text, repertoire));
    }
}
