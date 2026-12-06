package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.TenantId;

/** The piper's own usual length for one tune type, replacing the engine's default for new tunes. */
@Entity
@Table(name = "usual_length")
public class UsualLengthEntity {

    /** Whose it is (migration V16): given and checked by Hibernate, from the current account (AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TuneType type;

    @Column(name = "length_seconds", nullable = false)
    private int lengthSeconds;

    /** For JPA. */
    protected UsualLengthEntity() {
    }

    UsualLengthEntity(TuneType type, int lengthSeconds) {
        this.type = type;
        this.lengthSeconds = lengthSeconds;
    }

    public TuneType getType() {
        return type;
    }

    public int getLengthSeconds() {
        return lengthSeconds;
    }
}
