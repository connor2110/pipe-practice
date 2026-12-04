package io.github.connor2110.pipepractice.cli;

import io.github.connor2110.pipepractice.cli.json.JsonFiles;
import io.github.connor2110.pipepractice.cli.json.PracticeSetup;
import io.github.connor2110.pipepractice.engine.Recommendation;
import io.github.connor2110.pipepractice.engine.RecommendationRequest;
import io.github.connor2110.pipepractice.engine.Recommender;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import picocli.CommandLine.Option;

/**
 * The options both commands share: which files, which day, how long, which plan. Because the engine
 * is deterministic, {@code log} recomputes exactly the session {@code recommend} printed.
 */
final class SessionOptions {

    @Option(names = {"-r", "--repertoire"}, required = true, paramLabel = "FILE",
            description = "The repertoire file: tunes, fixed sets, session plans and settings.")
    Path repertoire;

    @Option(names = {"-l", "--log"}, required = true, paramLabel = "FILE",
            description = "The practice log. It is created if it doesn't exist.")
    Path log;

    @Option(names = {"-d", "--date"}, paramLabel = "YYYY-MM-DD", description = "Tonight's date. Default: today.")
    LocalDate date;

    @Option(names = {"-m", "--minutes"}, description = "Tonight's length. Default: your usual length.")
    Integer minutes;

    @Option(names = {"-p", "--plan"}, paramLabel = "PLAN_ID",
            description = "Use this session plan instead of the next one in the rotation.")
    String planId;

    /** Reads the files, works out tonight's recommendation and makes the piper's edits to it. */
    Tonight recommend(EditOptions edits) {
        PracticeSetup setup = JsonFiles.readSetup(repertoire);
        PracticeLog practiceLog = JsonFiles.readLog(log);
        LocalDate tonight = date != null ? date : LocalDate.now();
        Duration length = minutes != null ? Duration.ofMinutes(minutes) : setup.settings().usualLength();
        RecommendationRequest request = new RecommendationRequest(setup.repertoire(), setup.plans(), setup.settings(),
                practiceLog, tonight, length, Optional.ofNullable(planId));
        Recommender recommender = new Recommender();
        Recommendation recommendation = recommender.recommend(request);
        return new Tonight(setup, request, recommendation, edits.apply(recommender, request, recommendation));
    }
}
