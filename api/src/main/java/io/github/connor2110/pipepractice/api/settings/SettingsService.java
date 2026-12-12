package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The piper's settings: one record, read and replaced whole. The Settings screen and the
 * assistant (builder note 33) change them the same way, here.
 */
@Service
public class SettingsService {

    /**
     * @param usualMinutes the usual session length, which tonight's length defaults to
     * @param targetDate the date in charge today, from the dates to be ready for (DatesService),
     *     as an app from before several dates knows it. A PUT that gives another one changes the
     *     date in charge (or adds one if none is), and one with none removes it; the same date
     *     changes nothing. The app since several dates sends back what it was given.
     * @param targetName that date's name ("Winter competition"), at most 100 characters once
     *     stripped: given with a date, and only then
     * @param usualLengths each tune type's usual length in seconds, what a new tune starts with
     *     (every type but the piobaireachd, which is short, medium or long). Optional in a PUT:
     *     left out, the lengths stay as they are.
     * @param piobaireachdLengths a short, medium and long piobaireachd's length in seconds, what a
     *     new piobaireachd starts with. Optional in a PUT, like {@code usualLengths}.
     * @param advanced focus tunes, timed blocks, and the tune keys setting. Optional in a PUT: left
     *     out, it stays as it is.
     * @param tuneKeys under Advanced: tunes have keys, and an item prefers different keys. Optional
     *     in a PUT, like {@code advanced}.
     * @param restSeconds the rest between every two items of a session, 0 to 600 seconds in half
     *     minutes (0 for none); it counts towards the session's time. Optional in a PUT, like
     *     {@code advanced}.
     * @param version the settings' version (Versions), in an answer; a PUT's is ignored (the
     *     If-Match header carries the one the change was made from)
     * @param datesSeparately in a PUT, true from the app since several dates, which changes dates
     *     one at a time (/dates): then {@code targetDate} and {@code targetName} are ignored, so a
     *     save can't put back a date removed since the settings were read. Left out (an app from
     *     before, and the assistant until it has date tools of its own), they set the date in charge.
     *     Never in an answer.
     */
    public record SettingsBody(@Min(1) @Max(600) int usualMinutes, LocalDate targetDate, String targetName,
            Map<TuneType, Integer> usualLengths, Map<PiobaireachdLength, Integer> piobaireachdLengths,
            Boolean advanced, Boolean tuneKeys, @Min(0) @Max(600) Integer restSeconds, Long version,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
            Boolean datesSeparately) {
    }

    private final SettingsRepository settings;
    private final UsualLengths usualLengths;
    private final DatesService dates;
    private final jakarta.persistence.EntityManager entities;

    SettingsService(SettingsRepository settings, UsualLengths usualLengths, DatesService dates,
            jakarta.persistence.EntityManager entities) {
        this.settings = settings;
        this.usualLengths = usualLengths;
        this.dates = dates;
        this.entities = entities;
    }

    @Transactional // A new account's settings are made on first use.
    public SettingsBody get() {
        return body(only());
    }

    /**
     * The assistant's settings change, which the piper confirmed from a card showing before and
     * after: without {@code datesSeparately} it may move or remove the date in charge.
     */
    @Transactional
    public SettingsBody replace(SettingsBody body) {
        return replace(body, null, true);
    }

    /**
     * A save from the app. Without {@code datesSeparately} (an app from before several dates), its
     * date may add one when none is in charge, but not change or remove the date in charge: that's
     * refused as changed on another device (DatesService.setInCharge).
     *
     * @param expected the version the change was made from (Versions); null checks nothing
     */
    @Transactional
    public SettingsBody replace(SettingsBody body, Long expected) {
        return replace(body, expected, false);
    }

    private SettingsBody replace(SettingsBody body, Long expected, boolean mayMoveTheDate) {
        SettingsEntity row = only();
        io.github.connor2110.pipepractice.api.Versions.check(expected, row.getVersion());
        boolean oneDate = !Boolean.TRUE.equals(body.datesSeparately());
        String name = body.targetName() == null || body.targetName().isBlank() ? null : body.targetName().strip();
        if (oneDate && (body.targetDate() == null) != (name == null)) {
            throw new IllegalArgumentException("A date to be ready for needs a name, and a name needs a date");
        }
        row.setUsualMinutes(body.usualMinutes());
        if (body.advanced() != null) {
            row.setAdvanced(body.advanced());
        }
        if (body.tuneKeys() != null) {
            row.setTuneKeys(body.tuneKeys());
        }
        if (body.restSeconds() != null) {
            row.setRestSeconds(body.restSeconds());
        }
        if (body.usualLengths() != null) {
            usualLengths.replace(body.usualLengths());
        }
        if (body.piobaireachdLengths() != null) {
            usualLengths.replacePiobaireachd(body.piobaireachdLengths());
        }
        // Every save is one new version, saved now, so the answer carries it for the app's next save.
        // A change to the row itself makes it; one only to the usual lengths' own tables doesn't,
        // so then the version is moved on by hand.
        long before = row.getVersion();
        entities.flush();
        if (row.getVersion() == before) {
            entities.lock(row, jakarta.persistence.LockModeType.PESSIMISTIC_FORCE_INCREMENT);
            entities.flush();
        }
        // The date after the row: its old columns are filled with the date in charge, never by the row.
        if (oneDate) {
            dates.setInCharge(body.targetDate(), name, mayMoveTheDate);
        }
        return body(row);
    }

    private SettingsBody body(SettingsEntity row) {
        java.util.Optional<ReadyDateEntity> inCharge = dates.inChargeToday();
        return new SettingsBody(row.getUsualMinutes(), inCharge.map(ReadyDateEntity::getDay).orElse(null),
                inCharge.map(ReadyDateEntity::getName).orElse(null), usualLengths.all(),
                usualLengths.piobaireachd(), row.isAdvanced(), row.isTuneKeys(), row.getRestSeconds(), row.getVersion(), null);
    }

    /** The current account's, made with the defaults the first time. */
    private SettingsEntity only() {
        return settings.current();
    }
}
