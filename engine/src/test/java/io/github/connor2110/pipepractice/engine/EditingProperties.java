package io.github.connor2110.pipepractice.engine;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.Generators.Scenario;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.IntRange;

/** Properties of "fill in" and "suggest a replacement". */
class EditingProperties {

    private final Recommender recommender = new Recommender();

    @Provide
    Arbitrary<Scenario> scenarios() {
        return Generators.scenarios(6);
    }

    // Filling the plan's items one at a time gives exactly the recommendation: "fill in" follows
    // the same rules, and counts what is already in tonight's session the same way.
    @Property
    void fillingThePlanItemByItemGivesTheRecommendation(@ForAll("scenarios") Scenario scenario) {
        RecommendationRequest request = scenario.request();
        Recommendation recommendation = recommender.recommend(request);

        List<PracticeItem> filled = new ArrayList<>();
        for (Block block : recommendation.plan().blocks()) {
            for (int n = 0; n < block.count(); n++) {
                recommender.fill(request, filled, block.kind()).ifPresent(filled::add);
            }
        }

        assertThat(filled).isEqualTo(recommendation.session().items());
    }

    // A replacement is the same kind of item, and reuses a removed tune only once every other tune
    // of its type in rotation is already in the replacement.
    @Property
    void aReplacementIsTheSameKindAndAvoidsTheRemovedTunes(
            @ForAll("scenarios") Scenario scenario, @ForAll @IntRange(min = 0, max = 20) int index) {
        RecommendationRequest request = scenario.request();
        List<PracticeItem> tonight = recommender.recommend(request).session().items();
        Assume.that(!tonight.isEmpty());
        PracticeItem removed = tonight.get(index % tonight.size());

        Optional<PracticeItem> replacement = recommender.replace(request, tonight, index % tonight.size());

        replacement.ifPresent(item -> {
            assertThat(item).isNotEqualTo(removed);
            assertThat(item.kind()).isEqualTo(removed.kind());
            if (!(item instanceof PracticeItem.FixedSetItem)) {
                for (Tune tune : item.tunes()) {
                    if (removed.tunes().contains(tune)) {
                        List<Tune> others = scenario.repertoire().inRotation(tune.type()).stream()
                                .filter(other -> !removed.tunes().contains(other))
                                .toList();
                        assertThat(item.tunes()).containsAll(others);
                    }
                }
            }
        });
    }

    // A replacement for a fixed set is another fixed set in rotation, when there is one.
    @Property
    void aFixedSetIsReplacedByAnotherWhenThereIsOne(@ForAll("scenarios") Scenario scenario) {
        RecommendationRequest request = scenario.request();
        List<PracticeItem> tonight = recommender.recommend(request).session().items();
        int setIndex = indexOfFixedSet(tonight);
        Assume.that(setIndex >= 0);
        var removed = (PracticeItem.FixedSetItem) tonight.get(setIndex);
        long othersInRotation = scenario.repertoire().fixedSets().stream()
                .filter(set -> set.inRotation() && !set.equals(removed.fixedSet()))
                .count();

        Optional<PracticeItem> replacement = recommender.replace(request, tonight, setIndex);

        assertThat(replacement.isPresent()).isEqualTo(othersInRotation > 0);
        replacement.ifPresent(item -> assertThat(item.kind()).isEqualTo(new ItemKind.AnyFixedSet()));
    }

    private static int indexOfFixedSet(List<PracticeItem> items) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof PracticeItem.FixedSetItem) {
                return i;
            }
        }
        return -1;
    }
}
