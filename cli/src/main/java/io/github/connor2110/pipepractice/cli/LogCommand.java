package io.github.connor2110.pipepractice.cli;

import io.github.connor2110.pipepractice.cli.json.JsonFiles;
import io.github.connor2110.pipepractice.engine.PracticeItem;
import io.github.connor2110.pipepractice.engine.Recommendation;
import io.github.connor2110.pipepractice.engine.Streaks;
import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import picocli.CommandLine.Command;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

@Command(name = "log", mixinStandardHelpOptions = true,
        description = "Adds tonight's session, with any edits, to the log as played.")
final class LogCommand implements Callable<Integer> {

    @Mixin
    SessionOptions options;

    @Mixin
    EditOptions edits;

    @Option(names = "--with-date-additions", description = "Also log the items offered for the target date.")
    boolean withDateAdditions;

    @Option(names = "--not-played", split = ",", paramLabel = "TUNE_ID",
            description = "Tunes in the session you didn't play, for a partial run. Comma-separated ids.")
    List<String> notPlayed = new ArrayList<>();

    @Spec
    CommandSpec spec;

    @Override
    public Integer call() {
        Tonight tonight = options.recommend(edits);
        Recommendation recommendation = tonight.recommendation();

        List<PracticeItem> items = new ArrayList<>(tonight.toPlay().items());
        if (withDateAdditions) {
            recommendation.dateReport().ifPresent(report -> items.addAll(report.offeredAdditions()));
        }
        List<String> tunesInSession = items.stream().flatMap(item -> item.tunes().stream()).map(Tune::id).toList();
        for (String tuneId : notPlayed) {
            if (!tunesInSession.contains(tuneId)) {
                throw new IllegalArgumentException(tuneId + " isn't in tonight's session");
            }
        }

        LoggedSession played = new LoggedSession(tonight.request().date(), Optional.of(recommendation.plan().id()),
                // A timed block, such as a warm-up, isn't logged.
                items.stream().filter(item -> !(item instanceof PracticeItem.Timed))
                        .map(item -> item.asPlayed(tune -> !notPlayed.contains(tune.id()))).toList());
        PracticeLog logged = tonight.request().log().append(played);
        JsonFiles.writeLog(options.log, logged);

        spec.commandLine().getOut().printf("Logged %d item(s) for %s, %s. %s%n", items.size(),
                tonight.request().date(), recommendation.plan().name(),
                SessionPrinter.streakLine(Streaks.of(logged, tonight.request().date())));
        return 0;
    }
}
