package io.github.connor2110.pipepractice.engine;

import static io.github.connor2110.pipepractice.engine.Fixtures.TODAY;
import static io.github.connor2110.pipepractice.engine.Fixtures.log;
import static io.github.connor2110.pipepractice.engine.Fixtures.msrs;
import static io.github.connor2110.pipepractice.engine.Fixtures.plan;
import static io.github.connor2110.pipepractice.engine.Fixtures.session;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PlanRotationTest {

    // Listed out of order on purpose: the rotation follows position, not list order.
    private final SessionPlan c = plan("C", 3, msrs(1));
    private final SessionPlan a = plan("A", 1, msrs(1));
    private final SessionPlan b = plan("B", 2, msrs(1));
    private final List<SessionPlan> plans = List.of(c, a, b);

    @Test
    void anEmptyLogStartsAtTheFirstPosition() {
        assertThat(PlanRotation.next(plans, PracticeLog.EMPTY)).isEqualTo(a);
    }

    @Test
    void tonightsPlanIsTheOneAfterThePlanLastLogged() {
        assertThat(PlanRotation.next(plans, log(session(TODAY, "A")))).isEqualTo(b);
        assertThat(PlanRotation.next(plans, log(session(TODAY, "B")))).isEqualTo(c);
    }

    @Test
    void afterTheLastPlanItGoesBackToTheFirst() {
        assertThat(PlanRotation.next(plans, log(session(TODAY, "C")))).isEqualTo(a);
    }

    @Test
    void aPlanPickedByHandMovesTheRotationOnFromThere() {
        PracticeLog log = log(session(TODAY.minusDays(1), "A"), session(TODAY, "C"));

        assertThat(PlanRotation.next(plans, log)).isEqualTo(a);
    }

    @Test
    void offPlanSessionsDoNotMoveTheRotation() {
        PracticeLog log = log(session(TODAY.minusDays(1), "A"), session(TODAY, null));

        assertThat(PlanRotation.next(plans, log)).isEqualTo(b);
    }

    @Test
    void aSessionStoppedBeforeAnythingWasPlayedDoesNotMoveTheRotation() {
        LoggedSession stopped = new LoggedSession(TODAY, Optional.of("B"),
                List.of(new PlayedItem.TunesPlayed(List.of(new PlayedTune("reel-1", false)))));
        PracticeLog log = log(session(TODAY.minusDays(1), "A"), stopped);

        assertThat(PlanRotation.next(plans, log)).isEqualTo(b);
    }

    @Test
    void aSessionWhosePlanHadNothingToPlayStillMovesTheRotation() {
        PracticeLog log = log(session(TODAY.minusDays(1), "A"), session(TODAY, "B"));

        assertThat(PlanRotation.next(plans, log)).isEqualTo(c);
    }

    @Test
    void aDeletedPlanInTheLogStartsAgainAtTheFirst() {
        assertThat(PlanRotation.next(plans, log(session(TODAY, "gone")))).isEqualTo(a);
    }
}
