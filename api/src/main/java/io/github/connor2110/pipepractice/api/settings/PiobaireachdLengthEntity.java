package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.TenantId;

/** The piper's own length for one piobaireachd size, replacing the engine's for new tunes. */
@Entity
@Table(name = "piobaireachd_length")
public class PiobaireachdLengthEntity {

    /** Whose it is (migration V16): given and checked by Hibernate, from the current account (AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PiobaireachdLength size;

    @Column(name = "length_seconds", nullable = false)
    private int lengthSeconds;

    /** For JPA. */
    protected PiobaireachdLengthEntity() {
    }

    PiobaireachdLengthEntity(PiobaireachdLength size, int lengthSeconds) {
        this.size = size;
        this.lengthSeconds = lengthSeconds;
    }

    public PiobaireachdLength getSize() {
        return size;
    }

    public int getLengthSeconds() {
        return lengthSeconds;
    }
}
