package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.Settings;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import org.hibernate.annotations.TenantId;

/** A piper's settings, one row per account: the usual session length, the optional target date, and the rest. */
@Entity
@Table(name = "settings")
public class SettingsEntity {

    /** Whose it is (migration V16): given and checked by Hibernate, from the current account (AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Changed with every save: a change from an older one is refused (Versions, migration V26). */
    @jakarta.persistence.Version
    private long version;

    @Column(name = "usual_minutes", nullable = false)
    private int usualMinutes;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Column(name = "target_name")
    private String targetName;

    /** Advanced: focus tunes, and later warm-up blocks and tune keys (Connor, 5 Dec 2026). */
    @Column(nullable = false)
    private boolean advanced;

    /** Tune keys, under Advanced: a tune's key, and items prefer different keys. */
    @Column(name = "tune_keys", nullable = false)
    private boolean tuneKeys;

    /** The rest between every two items of a session, in seconds: 0 to 600, in half minutes. */
    @Column(name = "rest_seconds", nullable = false)
    private int restSeconds;

    /** For JPA, and a new account's settings: 30 minutes, no date, Advanced off, 2-minute rests (the defaults V1 to V14 gave). */
    protected SettingsEntity() {
        this.usualMinutes = 30;
        this.restSeconds = 120;
    }

    /** The date and its name come together: both or neither. */
    void update(int usualMinutes, LocalDate targetDate, String targetName) {
        if ((targetDate == null) != (targetName == null)) {
            throw new IllegalArgumentException("A date to be ready for needs a name, and a name needs a date");
        }
        this.usualMinutes = usualMinutes;
        this.targetDate = targetDate;
        this.targetName = targetName;
    }

    void setAdvanced(boolean advanced) {
        this.advanced = advanced;
    }

    public long getVersion() {
        return version;
    }

    public boolean isAdvanced() {
        return advanced;
    }

    void setTuneKeys(boolean tuneKeys) {
        this.tuneKeys = tuneKeys;
    }

    public boolean isTuneKeys() {
        return tuneKeys;
    }

    void setRestSeconds(int restSeconds) {
        if (restSeconds < 0 || restSeconds > 600 || restSeconds % 30 != 0) {
            throw new IllegalArgumentException("A rest is 0 to 10 minutes, in half minutes");
        }
        this.restSeconds = restSeconds;
    }

    public int getRestSeconds() {
        return restSeconds;
    }

    public Settings toEngine() {
        return new Settings(Duration.ofMinutes(usualMinutes), Optional.ofNullable(targetDate),
                Duration.ofSeconds(restSeconds));
    }

    public int getUsualMinutes() {
        return usualMinutes;
    }

    public LocalDate getTargetDate() {
        return targetDate;
    }

    public String getTargetName() {
        return targetName;
    }
}
