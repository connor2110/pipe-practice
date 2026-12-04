package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.Generators.Scenario;
import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.util.List;
import java.util.Optional;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/** The section 5 properties about how the log is counted. */
class PlayHistoryProperties {

    @Provide
    Arbitrary<Scenario> scenarios() {
        return Generators.scenarios(6);
    }

    // Playing a fixed set never changes the play count of a tune.
    @Property
    void playingAFixedSetNeverChangesATunesPlayCount(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 0, max = 10) int index,
            @ForAll boolean inFull) {
        List<FixedSet> sets = scenario.repertoire().fixedSets();
        Assume.that(!sets.isEmpty());
        PlayedItem setPlayed = new PlayedItem.FixedSetPlayed(sets.get(index % sets.size()).id(), inFull);

        PlayHistory before = PlayHistory.of(scenario.log(), TODAY);
        PlayHistory after = PlayHistory.of(scenario.log().append(offPlan(setPlayed)), TODAY);

        for (Tune tune : scenario.repertoire().tunes()) {
            assertThat(after.tunePlays(tune.id())).isEqualTo(before.tunePlays(tune.id()));
            assertThat(after.tuneLastPlayed(tune.id())).isEqualTo(before.tuneLastPlayed(tune.id()));
        }
    }

    // A partial run counts only the tunes actually played.
    @Property
    void aPartialRunCountsOnlyTheTunesActuallyPlayed(@ForAll("scenariosWithARun") ScenarioWithRun input) {
        PlayHistory before = PlayHistory.of(input.scenario().log(), TODAY);
        PlayHistory after = PlayHistory.of(input.scenario().log().append(offPlan(input.run())), TODAY);

        for (Tune tune : input.scenario().repertoire().tunes()) {
            long timesPlayed = input.run().tunes().stream()
                    .filter(played -> played.played() && played.tuneId().equals(tune.id()))
                    .count();
            assertThat(after.tunePlays(tune.id()) - before.tunePlays(tune.id())).isEqualTo((int) timesPlayed);
        }
    }

    @Provide
    Arbitrary<ScenarioWithRun> scenariosWithARun() {
        return scenarios()
                .filter(scenario -> !scenario.repertoire().tunes().isEmpty())
                .flatMap(scenario -> {
                    Arbitrary<PlayedTune> tune = Combinators.combine(
                                    Arbitraries.of(scenario.repertoire().tunes()).map(Tune::id), Arbitraries.of(true, false))
                            .as(PlayedTune::new);
                    return tune.list().ofMinSize(1).ofMaxSize(4)
                            .map(tunes -> new ScenarioWithRun(scenario, new PlayedItem.TunesPlayed(tunes)));
                });
    }

    record ScenarioWithRun(Scenario scenario, PlayedItem.TunesPlayed run) {
    }

    private static LoggedSession offPlan(PlayedItem item) {
        return new LoggedSession(TODAY, Optional.empty(), List.of(item));
    }
}
