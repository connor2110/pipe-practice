package io.github.connor2110.pipepractice.cli;

import io.github.connor2110.pipepractice.cli.json.PracticeSetup;
import io.github.connor2110.pipepractice.engine.Recommendation;
import io.github.connor2110.pipepractice.engine.RecommendationRequest;

/** Tonight's request and the engine's recommendation for it. */
record Tonight(PracticeSetup setup, RecommendationRequest request, Recommendation recommendation) {

    String printed() {
        return SessionPrinter.print(recommendation, setup.repertoire(), request.date(), request.length());
    }
}
