package io.github.connor2110.pipepractice.api.settings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The piper's settings: one record, read and replaced whole. */
@RestController
@RequestMapping("/settings")
class SettingsController {

    /**
     * @param usualMinutes the usual session length, which tonight's length defaults to
     * @param targetDate optional: everything gets a play in the 14 days up to it
     * @param targetName the date's name ("Winter competition"), at most 100 characters once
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
     */
    record SettingsBody(@Min(1) @Max(600) int usualMinutes, LocalDate targetDate, String targetName,
            Map<TuneType, Integer> usualLengths, Map<PiobaireachdLength, Integer> piobaireachdLengths,
            Boolean advanced, Boolean tuneKeys, @Min(0) @Max(600) Integer restSeconds) {
    }

    /** The target_name column's size. */
    private static final int MAX_NAME_LENGTH = 100;

    private final SettingsRepository settings;
    private final UsualLengths usualLengths;

    SettingsController(SettingsRepository settings, UsualLengths usualLengths) {
        this.settings = settings;
        this.usualLengths = usualLengths;
    }

    @GetMapping
    @Transactional // A new account's settings are made on first use.
    SettingsBody get() {
        return body(only());
    }

    @PutMapping
    @Transactional
    SettingsBody replace(@Valid @RequestBody SettingsBody body) {
        SettingsEntity row = only();
        String name = body.targetName() == null || body.targetName().isBlank() ? null : body.targetName().strip();
        // Checked once stripped, so spaces round a name that fits don't count against it.
        if (name != null && name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("A date's name can be at most " + MAX_NAME_LENGTH + " characters");
        }
        row.update(body.usualMinutes(), body.targetDate(), name);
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
        return body(row);
    }

    private SettingsBody body(SettingsEntity row) {
        return new SettingsBody(row.getUsualMinutes(), row.getTargetDate(), row.getTargetName(), usualLengths.all(),
                usualLengths.piobaireachd(), row.isAdvanced(), row.isTuneKeys(), row.getRestSeconds());
    }

    /** The current account's, made with the defaults the first time. */
    private SettingsEntity only() {
        return settings.current();
    }
}
