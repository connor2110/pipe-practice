package io.github.connor2110.pipepractice.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LengthsTest {

    @Test
    void readsMinutesAndSeconds() {
        assertThat(Lengths.parse("1:50")).isEqualTo(Duration.ofSeconds(110));
        assertThat(Lengths.parse(" 12:00 ")).isEqualTo(Duration.ofMinutes(12));
    }

    @Test
    void writesMinutesAndSecondsWithMinutesPastAnHour() {
        assertThat(Lengths.format(Duration.ofSeconds(65))).isEqualTo("1:05");
        assertThat(Lengths.format(Duration.ofMinutes(75))).isEqualTo("75:00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"110", "1:5", "1:60", "one minute", ""})
    void rejectsAnythingElse(String text) {
        assertThatIllegalArgumentException().isThrownBy(() -> Lengths.parse(text));
    }
}
