package io.github.connor2110.pipepractice.cli;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.cli.json.JsonFiles;
import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import picocli.CommandLine;

/** Runs the command line end to end on copies of the sample files. */
class PipePracticeCliTest {

    private static final Path SAMPLES = Path.of(System.getProperty("pipe-practice.samples"));

    @TempDir
    Path folder;

    private Path repertoire;
    private Path log;
    private final StringWriter out = new StringWriter();
    private final StringWriter err = new StringWriter();

    @BeforeEach
    void copySamples() throws IOException {
        repertoire = Files.copy(SAMPLES.resolve("repertoire.json"), folder.resolve("repertoire.json"));
        log = Files.copy(SAMPLES.resolve("log.json"), folder.resolve("log.json"), StandardCopyOption.REPLACE_EXISTING);
    }

    private int run(String... args) {
        CommandLine commandLine = PipePracticeCli.commandLine();
        commandLine.setOut(new PrintWriter(out, true));
        commandLine.setErr(new PrintWriter(err, true));
        return commandLine.execute(args);
    }

    private int runOnSamples(String command, String date, String... more) {
        List<String> args = new ArrayList<>(List.of(command, "-r", repertoire.toString(), "-l", log.toString(),
                "-d", date));
        args.addAll(List.of(more));
        return run(args.toArray(String[]::new));
    }

    @Test
    void recommendsTheNextPlanForTheUsualLength() {
        assertThat(runOnSamples("recommend", "2026-12-04")).isZero();

        assertThat(out.toString())
                .startsWith("Plan A: 3/4s, MSRs and a piobaireachd for Friday 4 December 2026, 30:00 available")
                // 18:00 of items, and a 2-minute rest between every two of the four.
                .contains("3/4 marches (3)", "MSR", "piobaireachd", "3 rests of 2:00          6:00",
                        "Total                   24:00")
                .doesNotContain("Suggested");
    }

    @Test
    void printsTheStreak() {
        // The sample log's nights are 24, 26 and 28 November: no two in a row.
        assertThat(runOnSamples("recommend", "2026-11-29")).isZero();
        assertThat(out.toString()).contains("1 night in a row (longest 1).");

        out.getBuffer().setLength(0);
        assertThat(runOnSamples("recommend", "2026-12-04")).isZero();
        assertThat(out.toString()).contains("No nights in a row just now (longest 1).");
    }

    @Test
    void logsEachTunePlayedInAFixedSet() {
        assertThat(runOnSamples("log", "2026-12-04", "--add", "set:band-msr", "--not-played", "reel-d")).isZero();

        PlayedItem set = JsonFiles.readLog(log).sessions().getLast().items().getLast();
        assertThat(set).isEqualTo(new PlayedItem.FixedSetPlayed("band-msr", List.of(
                new PlayedTune("m24-d", true), new PlayedTune("str-d", true), new PlayedTune("reel-d", false))));
    }

    @Test
    void suggestsWholeItemsToDropForAShortSession() {
        assertThat(runOnSamples("recommend", "2026-12-04", "-m", "15")).isZero();

        assertThat(out.toString())
                .contains("The plan is longer than tonight. Suggested:", "MSR: 2 -> 1", "To log that version");
    }

    @Test
    void logsTheSessionAndMovesTheRotationOn() {
        assertThat(runOnSamples("log", "2026-12-04")).isZero();

        PracticeLog written = JsonFiles.readLog(log);
        assertThat(written.sessions()).hasSize(4);
        LoggedSession tonight = written.sessions().getLast();
        assertThat(tonight.sessionPlanId()).contains("A");
        assertThat(tonight.items()).hasSize(4);
        assertThat(out.toString()).isEqualTo("Logged 4 item(s) for 2026-12-04, Plan A: 3/4s, MSRs and a piobaireachd. "
                + "1 night in a row (longest 1)." + System.lineSeparator());

        out.getBuffer().setLength(0);
        assertThat(runOnSamples("recommend", "2026-12-05")).isZero();
        assertThat(out.toString()).startsWith("Plan B");
    }

    @Test
    void logsAPartialRunWithOnlyTheTunesPlayed() {
        assertThat(runOnSamples("log", "2026-12-04", "--not-played", "piob-b")).isZero();

        LoggedSession tonight = JsonFiles.readLog(log).sessions().getLast();
        assertThat(tonight.items().getLast()).isEqualTo(
                new PlayedItem.TunesPlayed(List.of(new PlayedTune("piob-b", false))));
    }

    @Test
    void refusesToMarkATuneNotInTonightsSession() {
        assertThat(runOnSamples("log", "2026-12-04", "--not-played", "jig-a")).isEqualTo(1);

        assertThat(err.toString()).contains("Error: jig-a isn't in tonight's session");
        assertThat(JsonFiles.readLog(log).sessions()).hasSize(3);
    }

    @Test
    void showsTheTargetDateReportInTheFinalFortnight() throws IOException {
        Files.writeString(repertoire, Files.readString(repertoire)
                .replace("\"usualMinutes\": 30", "\"usualMinutes\": 30, \"targetDate\": \"2026-12-10\""));

        assertThat(runOnSamples("recommend", "2026-12-04")).isZero();

        assertThat(out.toString())
                .contains("Target date Thursday 10 December 2026: 6 day(s) after tonight.")
                .contains("add --with-date-additions")
                .contains("6/8 marches (3)");
    }

    @Test
    void showsTheSessionWithThePipersEdits() {
        assertThat(runOnSamples("recommend", "2026-12-04", "--replace", "2", "--remove", "4", "--add", "msr")).isZero();

        String printed = out.toString();
        String edited = printed.substring(printed.indexOf("With your edits:"));
        assertThat(edited)
                .contains("  1. 3/4 marches (3)", "  2. MSR", "  3. MSR", "  4. MSR")
                .doesNotContain("piobaireachd", "  5.");
    }

    @Test
    void warnsWhenTheEditsGoOverTonightsLength() {
        assertThat(runOnSamples("recommend", "2026-12-04", "--add", "piobaireachd", "--add", "piobaireachd")).isZero();

        // Two piobaireachd more: 37:00 of items, and five rests of 2:00.
        assertThat(out.toString()).contains("That is 17:00 over tonight's 30:00.");
    }

    @Test
    void logsTheEditedSession() {
        assertThat(runOnSamples("log", "2026-12-04", "--remove", "4", "--add", "set")).isZero();

        LoggedSession tonight = JsonFiles.readLog(log).sessions().getLast();
        assertThat(tonight.items()).hasSize(4);
        assertThat(tonight.items().getLast()).isInstanceOf(PlayedItem.FixedSetPlayed.class);
    }

    @Test
    void refusesAnItemNumberThatIsNotThere() {
        assertThat(runOnSamples("recommend", "2026-12-04", "--replace", "9")).isEqualTo(1);

        assertThat(err.toString()).contains("Error: There is no item 9 in tonight's session");
    }

    @Test
    void explainsBadInputInOneLine() {
        assertThat(runOnSamples("recommend", "2026-11-01")).isEqualTo(1);

        assertThat(err.toString()).startsWith("Error: The log has a session after 2026-11-01");
    }

    @Test
    void asksForACommand() {
        assertThat(run()).isEqualTo(2);

        assertThat(err.toString()).contains("Choose a command: recommend or log");
    }
}
