package io.github.connor2110.pipepractice.api.settings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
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
     */
    record SettingsBody(@Min(1) @Max(600) int usualMinutes, LocalDate targetDate) {

        static SettingsBody of(SettingsEntity settings) {
            return new SettingsBody(settings.getUsualMinutes(), settings.getTargetDate());
        }
    }

    private final SettingsRepository settings;

    SettingsController(SettingsRepository settings) {
        this.settings = settings;
    }

    @GetMapping
    @Transactional(readOnly = true)
    SettingsBody get() {
        return SettingsBody.of(only());
    }

    @PutMapping
    @Transactional
    SettingsBody replace(@Valid @RequestBody SettingsBody body) {
        SettingsEntity row = only();
        row.update(body.usualMinutes(), body.targetDate());
        return SettingsBody.of(row);
    }

    /** The first migration inserts the only row. */
    private SettingsEntity only() {
        return settings.findById(SettingsEntity.ONLY_ROW).orElseThrow();
    }
}
