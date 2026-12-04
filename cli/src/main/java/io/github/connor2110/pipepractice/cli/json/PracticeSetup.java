package io.github.connor2110.pipepractice.cli.json;

import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import java.util.List;

/** Everything in a repertoire file: the tunes and sets, the session plans and the settings. */
public record PracticeSetup(Repertoire repertoire, List<SessionPlan> plans, Settings settings) {

    public PracticeSetup {
        plans = List.copyOf(plans);
    }
}
