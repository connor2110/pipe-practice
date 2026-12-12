package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.api.fixedset.FixedSetEntity;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.format.FormatEntity;
import io.github.connor2110.pipepractice.api.format.FormatRepository;
import io.github.connor2110.pipepractice.api.plan.SessionPlanEntity;
import io.github.connor2110.pipepractice.api.plan.SessionPlanRepository;
import io.github.connor2110.pipepractice.api.settings.SettingsEntity;
import io.github.connor2110.pipepractice.api.settings.SettingsRepository;
import io.github.connor2110.pipepractice.api.tune.TuneEntity;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import io.github.connor2110.pipepractice.engine.log.PracticeLog;
import io.github.connor2110.pipepractice.engine.model.Repertoire;
import io.github.connor2110.pipepractice.engine.model.SessionPlan;
import io.github.connor2110.pipepractice.engine.model.Settings;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything the engine needs, read from the database in its own terms. */
@Service
public class PracticeData {

    /**
     * The piper's data as of a date.
     *
     * @param log the log up to and including the date (later sessions are left out, so a past
     *     date can be looked at)
     * @param dates the dates to be ready for, soonest first, for their names (the engine has their days)
     */
    public record Snapshot(Repertoire repertoire, List<SessionPlan> plans, Settings settings, PracticeLog log,
            SettingsEntity settingsRow, List<io.github.connor2110.pipepractice.api.settings.DatesService.DateBody> dates) {

        /** The name of the date on this day (the first by name if two share it), or null. */
        public String nameOf(java.time.LocalDate day) {
            return dates.stream().filter(date -> date.day().equals(day)).findFirst()
                    .map(io.github.connor2110.pipepractice.api.settings.DatesService.DateBody::name).orElse(null);
        }
    }

    private final TuneRepository tunes;
    private final FormatRepository formats;
    private final FixedSetRepository fixedSets;
    private final SessionPlanRepository plans;
    private final SettingsRepository settings;
    private final PracticeSessionRepository sessions;
    private final io.github.connor2110.pipepractice.api.settings.DatesService dates;

    PracticeData(TuneRepository tunes, FormatRepository formats, FixedSetRepository fixedSets,
            SessionPlanRepository plans, SettingsRepository settings, PracticeSessionRepository sessions,
            io.github.connor2110.pipepractice.api.settings.DatesService dates) {
        this.tunes = tunes;
        this.formats = formats;
        this.fixedSets = fixedSets;
        this.plans = plans;
        this.settings = settings;
        this.sessions = sessions;
        this.dates = dates;
    }

    @Transactional // A new account's settings are made on first use.
    public Snapshot asOf(LocalDate date) {
        SettingsEntity settingsRow = settings.current();
        boolean advanced = settingsRow.isAdvanced();
        boolean tuneKeys = settingsRow.isTuneKeys();
        // Archived tunes, sets, formats and plans aren't recommended; a set plays without its archived tunes.
        java.util.Set<Long> archivedTunes = tunes.findAllByArchivedTrueOrderByName().stream().map(TuneEntity::getId)
                .collect(java.util.stream.Collectors.toSet());
        Repertoire repertoire = new Repertoire(
                tunes.findAllByArchivedFalseOrderById().stream().map(tune -> tune.toEngine(advanced, tuneKeys)).toList(),
                formats.findAllByArchivedFalseOrderById().stream().map(FormatEntity::toEngine).toList(),
                fixedSets.findAllByArchivedFalseOrderById().stream().map(set -> set.toEngine(archivedTunes)).toList());
        PracticeLog log = new PracticeLog(sessions.findAllByDateLessThanEqualOrderByDateAscIdAsc(date).stream()
                .map(PracticeSessionEntity::toEngine)
                .toList());
        var readyDates = dates.list();
        return new Snapshot(repertoire,
                plans.findAllByArchivedFalseOrderByRotationOrder().stream().map(SessionPlanEntity::toEngine).toList(),
                settingsRow.toEngine(readyDates.stream()
                        .map(io.github.connor2110.pipepractice.api.settings.DatesService.DateBody::day).toList()),
                log, settingsRow, readyDates);
    }
}
