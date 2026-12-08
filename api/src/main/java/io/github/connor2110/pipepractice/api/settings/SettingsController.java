package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.api.settings.SettingsService.SettingsBody;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The piper's settings: one record, read and replaced whole (SettingsService). */
@RestController
@RequestMapping("/settings")
class SettingsController {

    private final SettingsService settings;

    SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    SettingsBody get() {
        return settings.get();
    }

    @PutMapping
    SettingsBody replace(@Valid @RequestBody SettingsBody body) {
        return settings.replace(body);
    }
}
