package io.github.connor2110.pipepractice.engine;

import io.github.connor2110.pipepractice.engine.model.FixedSet;
import io.github.connor2110.pipepractice.engine.model.Tune;
import java.time.LocalDate;
import java.util.List;

/**
 * Where things stand for the target date, in its final 14 days. Everything in rotation should get
 * at least one play in that window. The engine suggests and never forces: the piper decides.
 *
 * @param targetDate the date
 * @param daysLeft days after tonight up to and including the date
 * @param offeredAdditions items offered for tunes and fixed sets that still need a play but whose
 *     kind isn't in tonight's session
 * @param tunesStillToPlay tunes that still need a play after tonight, with the additions accepted
 * @param setsStillToPlay fixed sets that still need a play after tonight, with the additions
 *     accepted
 * @param fitsInTimeLeft whether what is still to play fits in the days left at the usual session
 *     length. An estimate: it assumes one session a day.
 */
public record DateReport(
        LocalDate targetDate,
        long daysLeft,
        List<PracticeItem> offeredAdditions,
        List<Tune> tunesStillToPlay,
        List<FixedSet> setsStillToPlay,
        boolean fitsInTimeLeft) {

    public DateReport {
        offeredAdditions = List.copyOf(offeredAdditions);
        tunesStillToPlay = List.copyOf(tunesStillToPlay);
        setsStillToPlay = List.copyOf(setsStillToPlay);
    }

    /** True when everything has been played, or will be with tonight's session and the additions. */
    public boolean allCovered() {
        return tunesStillToPlay.isEmpty() && setsStillToPlay.isEmpty();
    }
}
