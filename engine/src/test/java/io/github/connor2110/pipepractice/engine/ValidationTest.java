package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.log;
import static io.github.connor2110.pipepractice.engine.Fixtures.msrs;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static io.github.connor2110.pipepractice.engine.Fixtures.tunes;
import static io.github.connor2110.pipepractice.engine.Fixtures.usual;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Bad input fails early, with a message a person can act on. */
class ValidationTest {

    private final Repertoire reels = Repertoire.ofTunes(tunes(TuneType.REEL, 2));

    @Test
    void aTuneNeedsALengthAboveZero() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Tune.of("reel-1", "Reel", TuneType.REEL, Duration.ZERO))
                .withMessage("Tune reel-1 needs a length above zero");
    }

    @Test
    void tuneIdsAreUnique() {
        List<Tune> twice = List.of(tunes(TuneType.REEL, 1).getFirst(), tunes(TuneType.REEL, 1).getFirst());

        assertThatIllegalArgumentException().isThrownBy(() -> Repertoire.ofTunes(twice))
                .withMessage("Two tunes share the id reel-1");
    }

    @Test
    void aFixedSetOnlyUsesTunesInTheRepertoire() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Repertoire(List.of(), List.of(), List.of(FixedSet.of("set", "Set", List.of("missing")))))
                .withMessage("Fixed set set has a tune that isn't in the repertoire: missing");
    }

    @Test
    void theLogIsInDateOrder() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> log(session(TODAY, null), session(TODAY.minusDays(1), null)))
                .withMessage("The log must be in date order, oldest first");
    }

    @Test
    void theLogHasNothingAfterTonight() {
        PracticeLog tomorrow = log(session(TODAY.plusDays(1), null));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> RecommendationRequest.usual(reels, List.of(plan("A", 1, msrs(1))), usual(30), tomorrow, TODAY))
                .withMessageStartingWith("The log has a session after");
    }

    @Test
    void aPlanOnlyUsesKnownFormatsAndFixedSets() {
        var unknownFormat = plan("A", 1, new Block(new ItemKind.OfFormat("polka"), 1));
        var unknownSet = plan("A", 1, new Block(new ItemKind.NamedFixedSet("medley"), 1));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> RecommendationRequest.usual(reels, List.of(unknownFormat), usual(30), PracticeLog.EMPTY, TODAY))
                .withMessage("Session plan A uses an unknown format: polka");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> RecommendationRequest.usual(reels, List.of(unknownSet), usual(30), PracticeLog.EMPTY, TODAY))
                .withMessage("Session plan A uses an unknown fixed set: medley");
    }

    @Test
    void plansHaveDifferentPositionsAndAPickedPlanMustExist() {
        var a = plan("A", 1, msrs(1));
        var b = plan("B", 1, msrs(1));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> RecommendationRequest.usual(reels, List.of(a, b), usual(30), PracticeLog.EMPTY, TODAY))
                .withMessage("Two session plans share a position in the rotation");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new RecommendationRequest(reels, List.of(a), usual(30), PracticeLog.EMPTY, TODAY,
                        Duration.ofMinutes(30), Optional.of("Z")))
                .withMessage("No session plan with the id Z");
    }
}
