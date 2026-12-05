package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.Tune;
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

/** A row of the tune table. The engine's {@link Tune} is made from it with {@link #toEngine()}. */
@Entity
@Table(name = "tune")
public class TuneEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TuneType type;

    @Column(name = "length_seconds", nullable = false)
    private int lengthSeconds;

    @Column(nullable = false)
    private String notes;

    @Column(name = "in_rotation", nullable = false)
    private boolean inRotation;

    /** For JPA. */
    protected TuneEntity() {
    }

    public TuneEntity(String name, TuneType type, int lengthSeconds, String notes, boolean inRotation) {
        update(name, type, lengthSeconds, notes, inRotation);
    }

    public final void update(String name, TuneType type, int lengthSeconds, String notes, boolean inRotation) {
        this.name = name;
        this.type = type;
        this.lengthSeconds = lengthSeconds;
        this.notes = notes;
        this.inRotation = inRotation;
    }

    /** The engine's tune. Its id is this row's id, as text. */
    public Tune toEngine() {
        return new Tune(String.valueOf(id), name, type, Duration.ofSeconds(lengthSeconds), notes, inRotation);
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

    public String getNotes() {
        return notes;
    }

    public boolean isInRotation() {
        return inRotation;
    }
}
