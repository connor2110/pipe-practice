package io.github.connor2110.pipepractice.api.fixedset;

import io.github.connor2110.pipepractice.engine.model.FixedSet;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.TenantId;

/**
 * A fixed set: a name, its tunes in playing order, and its own rotation flag. A deleted set the log
 * mentions stays as a row, marked deleted, and every query leaves it out.
 */
@Entity
@Table(name = "fixed_set")
@SQLRestriction("deleted = false")
public class FixedSetEntity {

    /** Whose it is (migration V16): given and checked by Hibernate, from the current account (AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "in_rotation", nullable = false)
    private boolean inRotation;

    @ElementCollection
    @CollectionTable(name = "fixed_set_tune", joinColumns = @JoinColumn(name = "fixed_set_id"))
    @OrderColumn(name = "position")
    @Column(name = "tune_id", nullable = false)
    private List<Long> tuneIds = new ArrayList<>();

    @Column(nullable = false)
    private boolean deleted;

    /** For JPA. */
    protected FixedSetEntity() {
    }

    public FixedSetEntity(String name, List<Long> tuneIds, boolean inRotation) {
        update(name, tuneIds, inRotation);
    }

    public final void update(String name, List<Long> tuneIds, boolean inRotation) {
        this.name = name;
        this.inRotation = inRotation;
        this.tuneIds.clear();
        this.tuneIds.addAll(tuneIds);
    }

    /** Takes a tune out of the set, wherever it comes. */
    public void removeTune(long tuneId) {
        tuneIds.removeIf(id -> id == tuneId);
    }

    /**
     * Deleted, but kept for the log: no query finds it again. It lets go of its tunes, which it will
     * never play again (the log keeps its own record of the tunes played in it), so they can still
     * be deleted themselves.
     */
    void markDeleted() {
        deleted = true;
        tuneIds.clear();
    }

    /** The engine's fixed set; ids are the rows' ids as text. */
    public FixedSet toEngine() {
        return new FixedSet(String.valueOf(id), name, tuneIds.stream().map(String::valueOf).toList(), inRotation);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public boolean isInRotation() {
        return inRotation;
    }

    public List<Long> getTuneIds() {
        return List.copyOf(tuneIds);
    }
}
