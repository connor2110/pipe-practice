package io.github.connor2110.pipepractice.api.session;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.PracticeItem;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class ItemBodyTest {

    private static Tune tune(String id, TuneType type) {
        return Tune.of(id, "Tune " + id, type, Duration.ofSeconds(70));
    }

    @Test
    void aGroupIsNamedInSentenceCaseSingularOrPlural() {
        assertThat(ItemBody.groupName(new PracticeItem.Group(TuneType.PIOBAIREACHD,
                List.of(tune("1", TuneType.PIOBAIREACHD))))).isEqualTo("Piobaireachd");
        assertThat(ItemBody.groupName(new PracticeItem.Group(TuneType.MARCH_3_4,
                List.of(tune("2", TuneType.MARCH_3_4), tune("3", TuneType.MARCH_3_4))))).isEqualTo("3/4 marches");
        assertThat(ItemBody.groupName(new PracticeItem.Group(TuneType.SLOW_AIR,
                List.of(tune("4", TuneType.SLOW_AIR))))).isEqualTo("Slow air");
    }
}
