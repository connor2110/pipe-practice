package io.github.connor2110.pipepractice.api.name;

import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A well-known tune name from the catalogue, suggested while a piper types a new tune's name.
 * Read-only here: {@link TuneNameImport} loads the list from a file kept outside the repository.
 */
@Entity
@Table(name = "tune_name")
public class TuneNameEntity {

    @Id
    private Long id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TuneType type;

    /** For JPA. */
    protected TuneNameEntity() {
    }

    public String getName() {
        return name;
    }

    public TuneType getType() {
        return type;
    }
}
