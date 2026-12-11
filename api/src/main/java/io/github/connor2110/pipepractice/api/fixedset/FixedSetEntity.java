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

    /** Changed with every save: a change from an older one is refused (Versions, migration V26). */
    @jakarta.persistence.Version
    private long version;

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

    /** Archived (builder note 33): out of the lists and recommendations, kept whole to restore. */
    @Column(nullable = false)
    private boolean archived;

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
     * The engine's fixed set; ids are the rows' ids as text. Its archived tunes are left out: it's
     * played without them while they're archived, and with them again once they're restored.
     */
    public FixedSet toEngine(java.util.Set<Long> archivedTunes) {
        return new FixedSet(String.valueOf(id), name,
                tuneIds.stream().filter(tuneId -> !archivedTunes.contains(tuneId)).map(String::valueOf).toList(), inRotation);
    }

    public boolean isArchived() {
        return archived;
    }

    /** Archives it, or restores it: it's kept whole either way. */
    public void setArchived(boolean archived) {
        this.archived = archived;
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

    public boolean isInRotation() {
        return inRotation;
    }

    public List<Long> getTuneIds() {
        return List.copyOf(tuneIds);
    }
}
