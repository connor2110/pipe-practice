package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.group;
import static io.github.connor2110.pipepractice.engine.Fixtures.ids;
import static io.github.connor2110.pipepractice.engine.Fixtures.msrs;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.repertoire;
import static io.github.connor2110.pipepractice.engine.Fixtures.request;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_2_4;
import static io.github.connor2110.pipepractice.engine.model.TuneType.MARCH_3_4;
import static io.github.connor2110.pipepractice.engine.model.TuneType.REEL;
import static io.github.connor2110.pipepractice.engine.model.TuneType.STRATHSPEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import java.util.List;
import org.junit.jupiter.api.Test;

/** "Fill in" an added item and "suggest a replacement" for a removed one. */
class EditingTest {

    private final Recommender recommender = new Recommender();
    private final Repertoire msrTunes = repertoire(tunes(MARCH_2_4, 3), tunes(STRATHSPEY, 3), tunes(REEL, 3));
    private final SessionPlan oneMsr = plan("A", 1, msrs(1));
    private final ItemKind msr = new ItemKind.OfFormat(Format.MSR.id());

    @Test
    void fillsAnAddedMsrWithTunesNotAlreadyInTonightsSession() {
        RecommendationRequest request = request(msrTunes, oneMsr, PracticeLog.EMPTY);
        List<PracticeItem> tonight = recommender.recommend(request).session().items();

        PracticeItem added = recommender.fill(request, tonight, msr).orElseThrow();

        assertThat(ids(added)).containsExactly("march-2-4-2", "strathspey-2", "reel-2");
    }

    @Test
    void fillingThePlansItemsOneByOneGivesTheRecommendation() {
        SessionPlan plan = plan("A", 1, msrs(2));
        RecommendationRequest request = request(msrTunes, plan, PracticeLog.EMPTY);
        List<PracticeItem> recommended = recommender.recommend(request).session().items();

        PracticeItem first = recommender.fill(request, List.of(), msr).orElseThrow();
        PracticeItem second = recommender.fill(request, List.of(first), msr).orElseThrow();

        assertThat(List.of(first, second)).isEqualTo(recommended);
    }

    @Test
    void fillsNothingWhenNothingInRotationCanFillIt() {
        RecommendationRequest request = request(repertoire(tunes(REEL, 1)), plan("A", 1, group(REEL, 1, 1)), PracticeLog.EMPTY);

        assertThat(recommender.fill(request, List.of(), msr)).isEmpty();
    }

    @Test
    void refusesToFillAFormatThatDoesNotExist() {
        RecommendationRequest request = request(msrTunes, oneMsr, PracticeLog.EMPTY);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> recommender.fill(request, List.of(), new ItemKind.OfFormat("polka")))
                .withMessage("Can't fill an unknown format: polka");
    }

    @Test
    void replacesARemovedMsrWithOneThatAvoidsItsTunes() {
        RecommendationRequest request = request(msrTunes, oneMsr, PracticeLog.EMPTY);
        List<PracticeItem> tonight = recommender.recommend(request).session().items();

        PracticeItem replacement = recommender.replace(request, tonight, 0).orElseThrow();

        assertThat(replacement.kind()).isEqualTo(msr);
        assertThat(ids(replacement)).doesNotContainAnyElementsOf(ids(tonight.getFirst()));
    }

    @Test
    void reusesARemovedTuneOnlyWhenItsTypeHasRunOutButNeverRepeatsOneInTheSet() {
        // Four 3/4 marches; the set of three is removed, so only one other is free.
        RecommendationRequest request = request(repertoire(tunes(MARCH_3_4, 4)), plan("A", 1, group(MARCH_3_4, 3, 1)),
                PracticeLog.EMPTY);
        List<PracticeItem> tonight = recommender.recommend(request).session().items();

        PracticeItem replacement = recommender.replace(request, tonight, 0).orElseThrow();

        assertThat(ids(replacement)).startsWith("march-3-4-4").doesNotHaveDuplicates();
    }

    @Test
    void suggestsNoReplacementWhenOnlyTheSameItemIsPossible() {
        RecommendationRequest request = request(repertoire(tunes(MARCH_2_4, 1), tunes(STRATHSPEY, 1), tunes(REEL, 1)),
                oneMsr, PracticeLog.EMPTY);
        List<PracticeItem> tonight = recommender.recommend(request).session().items();

        assertThat(recommender.replace(request, tonight, 0)).isEmpty();
    }

    @Test
    void replacesAFixedSetWithAnotherSet() {
        Repertoire repertoire = new Repertoire(tunes(REEL, 2), List.of(), List.of(
                FixedSet.of("medley-1", "Medley 1", List.of("reel-1", "reel-2")),
                FixedSet.of("medley-2", "Medley 2", List.of("reel-2"))));
        RecommendationRequest request = request(repertoire, plan("A", 1, new Block(new ItemKind.NamedFixedSet("medley-1"), 1)),
                PracticeLog.EMPTY);
        List<PracticeItem> tonight = recommender.recommend(request).session().items();

        PracticeItem replacement = recommender.replace(request, tonight, 0).orElseThrow();

        assertThat(replacement).isInstanceOfSatisfying(PracticeItem.FixedSetItem.class,
                set -> assertThat(set.fixedSet().id()).isEqualTo("medley-2"));
    }
}
