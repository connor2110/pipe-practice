package io.github.connor2110.pipepractice.cli.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonFilesTest {

    private static final Path SAMPLES = Path.of(System.getProperty("pipe-practice.samples"));

    @TempDir
    Path folder;

    @Test
    void readsTheSampleRepertoire() {
        PracticeSetup setup = JsonFiles.readSetup(SAMPLES.resolve("repertoire.json"));

        assertThat(setup.settings().usualLength()).isEqualTo(Duration.ofMinutes(30));
        assertThat(setup.settings().targetDate()).isEmpty();
        Tune defaultLength = setup.repertoire().tune("m24-a").orElseThrow();
        assertThat(defaultLength.length()).isEqualTo(TuneType.MARCH_2_4.defaultLength().orElseThrow());
        assertThat(setup.repertoire().tune("m24-b").orElseThrow().length()).isEqualTo(Duration.ofSeconds(125));
        assertThat(setup.repertoire().tune("piob-b").orElseThrow().length()).isEqualTo(PiobaireachdLength.SHORT.length());
        assertThat(setup.repertoire().tune("reel-e").orElseThrow().inRotation()).isFalse();
        assertThat(setup.plans()).hasSize(2);
        assertThat(setup.plans().getFirst().blocks()).containsExactly(
                new Block(new ItemKind.OfType(TuneType.MARCH_3_4, 3), 1),
                new Block(new ItemKind.OfFormat("msr"), 2),
                new Block(new ItemKind.OfType(TuneType.PIOBAIREACHD, 1), 1));
        assertThat(setup.plans().get(1).blocks()).contains(new Block(new ItemKind.AnyFixedSet(), 1));
    }

    @Test
    void readsTheSampleLog() {
        PracticeLog log = JsonFiles.readLog(SAMPLES.resolve("log.json"));

        assertThat(log.sessions()).hasSize(3);
        assertThat(log.lastSessionPlanId()).contains("B");
        assertThat(log.sessions().getLast().sessionPlanId()).isEmpty();
    }

    @Test
    void writesALogThatReadsBackTheSame() {
        PracticeLog log = new PracticeLog(List.of(
                new LoggedSession(LocalDate.of(2026, 12, 1), Optional.of("A"), List.of(
                        new PlayedItem.TunesPlayed(List.of(new PlayedTune("reel-a", true), new PlayedTune("reel-b", false))),
                        new PlayedItem.FixedSetPlayed("medley-1",
                                List.of(new PlayedTune("air-a", true), new PlayedTune("reel-a", false))))),
                new LoggedSession(LocalDate.of(2026, 12, 2), Optional.empty(), List.of())));
        Path file = folder.resolve("log.json");

        JsonFiles.writeLog(file, log);

        assertThat(JsonFiles.readLog(file)).isEqualTo(log);
    }

    @Test
    void aMissingLogFileIsAnEmptyLog() {
        assertThat(JsonFiles.readLog(folder.resolve("none.json"))).isEqualTo(PracticeLog.EMPTY);
    }

    @Test
    void aMistypedFieldIsAnErrorNotIgnored() throws IOException {
        Path file = write("""
                { "settings": { "usualMinutes": 30 }, "tunez": [] }
                """);

        assertThatIllegalArgumentException().isThrownBy(() -> JsonFiles.readSetup(file))
                .withMessageContaining("tunez");
    }

    @Test
    void aLogFromBeforeSetsRecordedTheirTunesSaysHowToFixIt() throws IOException {
        Path file = write("""
                { "sessions": [ { "date": "2026-12-01", "items": [ { "fixedSet": "medley-1", "complete": true } ] } ] }
                """);

        assertThatIllegalArgumentException().isThrownBy(() -> JsonFiles.readLog(file))
                .withMessageContaining("fixed set medley-1 without its tunes");
    }

    @Test
    void aPiobaireachdNeedsALength() throws IOException {
        Path file = write("""
                { "settings": { "usualMinutes": 30 },
                  "tunes": [ { "id": "p", "name": "Piobaireachd", "type": "piobaireachd" } ] }
                """);

        assertThatIllegalArgumentException().isThrownBy(() -> JsonFiles.readSetup(file))
                .withMessage("Tune p needs a length: short, medium, long or m:ss");
    }

    @Test
    void aBlockSaysExactlyOneThing() throws IOException {
        Path file = write("""
                { "settings": { "usualMinutes": 30 },
                  "sessionPlans": [ { "id": "A", "name": "A", "position": 1,
                                      "blocks": [ { "format": "msr", "type": "reel" } ] } ] }
                """);

        assertThatIllegalArgumentException().isThrownBy(() -> JsonFiles.readSetup(file))
                .withMessageStartingWith("A block needs exactly one of format, type, fixedSet, anyFixedSet or timed");
    }

    @Test
    void severalSetsOfOneTypeAreOneItem() throws IOException {
        Path file = write("""
                { "settings": { "usualMinutes": 30 },
                  "sessionPlans": [ { "id": "A", "name": "A", "position": 1,
                                      "blocks": [ { "type": "6/8 march", "size": 3, "count": 2 }, { "format": "msr", "count": 2 },
                                                  { "type": "piobaireachd", "count": 2 } ] } ] }
                """);

        // Piobaireachd are the exception: each an item of its own, so a short night can drop one.
        assertThat(JsonFiles.readSetup(file).plans().getFirst().blocks()).containsExactly(
                new Block(new ItemKind.OfType(TuneType.MARCH_6_8, 6), 1),
                new Block(new ItemKind.OfFormat("msr"), 2),
                new Block(new ItemKind.OfType(TuneType.PIOBAIREACHD, 1), 2));
    }

    @Test
    void aBlockOfOneTypeTakesAtMostTwentyTunes() throws IOException {
        Path file = write("""
                { "settings": { "usualMinutes": 30 },
                  "sessionPlans": [ { "id": "A", "name": "A", "position": 1,
                                      "blocks": [ { "type": "reel", "size": 5, "count": 5 } ] } ] }
                """);

        assertThatIllegalArgumentException().isThrownBy(() -> JsonFiles.readSetup(file))
                .withMessageStartingWith("A block of one type takes at most 20 tunes");
    }

    @Test
    void aTuneCanBeAFocusTuneAndHaveAKeyAndAPlanAWarmUp() throws IOException {
        Path file = write("""
                { "settings": { "usualMinutes": 30 },
                  "tunes": [ { "id": "r1", "name": "Made-up Reel", "type": "reel", "focus": true, "key": "b minor" },
                             { "id": "r2", "name": "Made-up Reel 2", "type": "reel", "key": "D" },
                             { "id": "r3", "name": "Made-up Reel 3", "type": "reel" } ],
                  "sessionPlans": [ { "id": "A", "name": "A", "position": 1,
                                      "blocks": [ { "timed": "Doublings", "minutes": 5 }, { "type": "reel", "size": 2 } ] } ] }
                """);

        PracticeSetup setup = JsonFiles.readSetup(file);

        Tune focus = setup.repertoire().tune("r1").orElseThrow();
        assertThat(focus.focus()).isTrue();
        assertThat(focus.key()).isEqualTo(TuneKey.B_MINOR);
        assertThat(setup.repertoire().tune("r2").orElseThrow().key()).isEqualTo(TuneKey.D);
        assertThat(setup.repertoire().tune("r3").orElseThrow()).satisfies(tune -> {
            assertThat(tune.focus()).isFalse();
            assertThat(tune.key()).isNull();
        });
        assertThat(setup.plans().getFirst().blocks().getFirst())
                .isEqualTo(new Block(new ItemKind.Timed("Doublings", Duration.ofMinutes(5)), 1));
    }

    @Test
    void anUnknownKeyOrATimedBlockWithoutMinutesSaysWhatsWrong() throws IOException {
        Path key = write("""
                { "settings": { "usualMinutes": 30 },
                  "tunes": [ { "id": "r1", "name": "Made-up Reel", "type": "reel", "key": "E" } ] }
                """);
        assertThatIllegalArgumentException().isThrownBy(() -> JsonFiles.readSetup(key))
                .withMessage("Tune r1 has key E: a key is A, D, B minor or G");

        Path minutes = write("""
                { "settings": { "usualMinutes": 30 },
                  "sessionPlans": [ { "id": "A", "name": "A", "position": 1, "blocks": [ { "timed": "Warm-up" } ] } ] }
                """);
        assertThatIllegalArgumentException().isThrownBy(() -> JsonFiles.readSetup(minutes))
                .withMessageStartingWith("A timed block needs its minutes");
    }

    private Path write(String json) throws IOException {
        return Files.writeString(folder.resolve("repertoire.json"), json);
    }
}
