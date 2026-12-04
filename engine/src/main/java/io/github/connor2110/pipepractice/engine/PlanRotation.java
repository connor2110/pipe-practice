package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import java.util.Comparator;
import java.util.List;

/**
 * Session plans rotate in order of position: A, B, C, A... Tonight's is the one after the plan
 * last logged, so a missed day never skips a plan, and a plan the piper picked by hand moves the
 * rotation on from there.
 */
public final class PlanRotation {

    private PlanRotation() {
    }

    /**
     * The plan after the one last logged. With an empty log, or when the last logged plan has since
     * been deleted, the first plan.
     */
    public static SessionPlan next(List<SessionPlan> plans, PracticeLog log) {
        List<SessionPlan> inOrder = plans.stream().sorted(Comparator.comparingInt(SessionPlan::position)).toList();
        int lastIndex = log.lastSessionPlanId()
                .map(id -> indexOf(inOrder, id))
                .orElse(-1);
        return inOrder.get((lastIndex + 1) % inOrder.size());
    }

    private static int indexOf(List<SessionPlan> plans, String id) {
        for (int i = 0; i < plans.size(); i++) {
            if (plans.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }
}
