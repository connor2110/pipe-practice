package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.Tune;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.TenantId;

/**
 * A row of the tune table. The engine's {@link Tune} is made from it with {@link #toEngine(boolean)}. A
 * deleted tune the log mentions stays as a row, marked deleted, and every query leaves it out.
 */
@Entity
@Table(name = "tune")
@SQLRestriction("deleted = false")
public class TuneEntity {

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

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TuneType type;

    @Column(name = "length_seconds", nullable = false)
    private int lengthSeconds;

    /** Empty for a piobaireachd, and for a tune added before parts were stored. */
    private Integer parts;

    @Column(nullable = false)
    private String notes;

    @Column(name = "in_rotation", nullable = false)
    private boolean inRotation;

    /** A focus tune: about twice as often, while Advanced is on. */
    @Column(nullable = false)
    private boolean focus;

    /** Its key, if the piper has said; used while Advanced and Tune keys are on. */
    @Enumerated(EnumType.STRING)
    @Column(name = "key")
    private TuneKey key;

    @Column(nullable = false)
    private boolean deleted;

    /** Archived (builder note 33): out of the lists and recommendations, kept whole to restore. */
    @Column(nullable = false)
    private boolean archived;

    /** For JPA. */
    protected TuneEntity() {
    }

    public TuneEntity(String name, TuneType type, int lengthSeconds, Integer parts, String notes, boolean inRotation) {
        update(name, type, lengthSeconds, parts, notes, inRotation);
    }

    public final void update(String name, TuneType type, int lengthSeconds, Integer parts, String notes,
            boolean inRotation) {
        this.name = name;
        this.type = type;
        this.lengthSeconds = lengthSeconds;
        this.parts = parts;
        this.notes = notes;
        this.inRotation = inRotation;
    }

    void setInRotation(boolean inRotation) {
        this.inRotation = inRotation;
    }

    void setFocus(boolean focus) {
        this.focus = focus;
    }

    void setKey(TuneKey key) {
        this.key = key;
    }

    /** Deleted, but kept for the log: no query finds it again. */
    void markDeleted() {
        deleted = true;
    }

    public boolean isArchived() {
        return archived;
    }

    /** Archives it, or restores it: it's kept whole either way. */
    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    /**
     * The engine's tune. Its id is this row's id, as text. It's a focus tune only while Advanced is
     * on: turned off, every tune of a type gets an even share again.
     */
    public Tune toEngine(boolean advanced) {
        return toEngine(advanced, false);
    }

    /** As {@link #toEngine(boolean)}, with its key only while Advanced and Tune keys are both on. */
    public Tune toEngine(boolean advanced, boolean tuneKeys) {
        return new Tune(String.valueOf(id), name, type, Duration.ofSeconds(lengthSeconds), notes, inRotation,
                advanced && focus, advanced && tuneKeys ? key : null);
    }

    public long getVersion() {
        return version;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public TuneType getType() {
        return type;
    }

    public int getLengthSeconds() {
        return lengthSeconds;
    }

    public Integer getParts() {
        return parts;
    }

    public String getNotes() {
        return notes;
    }

    public boolean isInRotation() {
        return inRotation;
    }

    public boolean isFocus() {
        return focus;
    }

    public TuneKey getKey() {
        return key;
    }
}
