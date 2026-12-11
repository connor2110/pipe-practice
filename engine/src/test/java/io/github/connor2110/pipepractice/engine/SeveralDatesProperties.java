package io.github.connor2110.pipepractice.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.Generators.Scenario;
import io.github.connor2110.pipepractice.engine.model.Settings;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/**
 * Several dates (builder note 54), for any repertoire, plans, log and dates: a date already passed
 * never changes tonight, and nor does one too far off to reach tonight's fortnight.
 */
class SeveralDatesProperties {

    private final Recommender recommender = new Recommender();

    @Provide
    Arbitrary<Scenario> scenarios() {
        return Generators.scenarios(5);
    }

    /** Up to three dates, from 30 days ago to 40 days on. */
    @Provide
    Arbitrary<List<Integer>> offsets() {
        return Arbitraries.integers().between(-30, 40).list().ofMaxSize(3);
    }

    private static Settings withDates(Scenario scenario, List<LocalDate> dates) {
        return new Settings(scenario.settings().usualLength(), dates, scenario.settings().rest());
    }

    private Recommendation tonight(Scenario scenario, Settings settings) {
        return recommender.recommend(RecommendationRequest.usual(
                scenario.repertoire(), scenario.plans(), settings, scenario.log(), Fixtures.TODAY));
    }

    private static List<LocalDate> days(List<Integer> offsets) {
        return offsets.stream().map(Fixtures.TODAY::plusDays).toList();
    }

    @Property
    void aDateAlreadyPassedChangesNothing(@ForAll("scenarios") Scenario scenario, @ForAll("offsets") List<Integer> offsets,
            @ForAll @IntRange(min = 1, max = 60) int daysAgo) {
        List<LocalDate> dates = days(offsets);
        List<LocalDate> withPast = new ArrayList<>(dates);
        withPast.add(Fixtures.TODAY.minusDays(daysAgo));

        assertThat(tonight(scenario, withDates(scenario, withPast)))
                .isEqualTo(tonight(scenario, withDates(scenario, dates)));
    }

    @Property
    void aDateTooFarOffToReachTonightsFortnightChangesNothing(@ForAll("scenarios") Scenario scenario,
            @ForAll("offsets") List<Integer> offsets, @ForAll @IntRange(min = 0, max = 30) int beyond) {
        List<LocalDate> dates = days(offsets);
        // At least 14 days after tonight and after every other date: neither in charge tonight nor
        // inside the fortnight of the one that is.
        LocalDate latest = dates.stream().filter(date -> date.isAfter(Fixtures.TODAY)).max(LocalDate::compareTo)
                .orElse(Fixtures.TODAY);
        List<LocalDate> withFar = new ArrayList<>(dates);
        withFar.add(latest.plusDays(DateCoverage.FINAL_DAYS + beyond));

        assertThat(tonight(scenario, withDates(scenario, withFar)))
                .isEqualTo(tonight(scenario, withDates(scenario, dates)));
    }
}
