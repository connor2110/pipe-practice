package io.github.connor2110.pipepractice.cli;

import io.github.connor2110.pipepractice.cli.json.PracticeSetup;
import io.github.connor2110.pipepractice.engine.Recommendation;
import io.github.connor2110.pipepractice.engine.RecommendationRequest;
import io.github.connor2110.pipepractice.engine.Session;
import java.util.Optional;

/**
 * Tonight's request, the engine's recommendation, and the session after the piper's edits (empty
 * when there were none).
 */
record Tonight(PracticeSetup setup, RecommendationRequest request, Recommendation recommendation, Optional<Session> edited) {

    /** What will be played: the edited session if there are edits, otherwise the plan as recommended. */
    Session toPlay() {
        return edited.orElse(recommendation.session());
    }

    String printed() {
        return SessionPrinter.print(recommendation, edited, setup.repertoire(), request.date(), request.length());
    }
}
