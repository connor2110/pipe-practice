package io.github.connor2110.pipepractice.api.format;

import io.github.connor2110.pipepractice.engine.model.Format;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.TenantId;

/** One of the piper's own formats: a name and the tune type of each slot, in order. */
@Entity
@Table(name = "format")
public class FormatEntity {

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

    @ElementCollection
    @CollectionTable(name = "format_slot", joinColumns = @JoinColumn(name = "format_id"))
    @OrderColumn(name = "position")
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private List<TuneType> slots = new ArrayList<>();

    /** For JPA. */
    protected FormatEntity() {
    }

    public FormatEntity(String name, List<TuneType> slots) {
        update(name, slots);
    }

    public final void update(String name, List<TuneType> slots) {
        this.name = name;
        this.slots.clear();
        this.slots.addAll(slots);
    }

    /** Archived (builder note 33): out of the lists and recommendations, kept whole to restore. */
    @Column(nullable = false)
    private boolean archived;

    /** The engine's format. Its id is this row's id as text; built-in ids are words, so they never clash. */
    public Format toEngine() {
        return new Format(String.valueOf(id), name, slots);
    }

    public long getVersion() {
        return version;
    }

    public Long getId() {
        return id;
    }

    public boolean isArchived() {
        return archived;
    }

    /** Archives it, or restores it: it's kept whole either way. */
    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public String getName() {
        return name;
    }

    public List<TuneType> getSlots() {
        return List.copyOf(slots);
    }
}
