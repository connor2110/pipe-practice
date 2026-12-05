package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.Settings;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;

/** The one row of settings: the usual session length and the optional target date. */
@Entity
@Table(name = "settings")
public class SettingsEntity {

    static final short ONLY_ROW = 1;

    @Id
    private Short id;

    @Column(name = "usual_minutes", nullable = false)
    private int usualMinutes;

    @Column(name = "target_date")
    private LocalDate targetDate;

    /** For JPA. */
    protected SettingsEntity() {
    }

    void update(int usualMinutes, LocalDate targetDate) {
        this.usualMinutes = usualMinutes;
        this.targetDate = targetDate;
    }

    public Settings toEngine() {
        return new Settings(Duration.ofMinutes(usualMinutes), Optional.ofNullable(targetDate));
    }

    public int getUsualMinutes() {
        return usualMinutes;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }
}
