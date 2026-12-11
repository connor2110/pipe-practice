package io.github.connor2110.pipepractice.api.plan;

import io.github.connor2110.pipepractice.engine.model.SessionPlan;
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
import org.hibernate.annotations.TenantId;

/** A session plan: its name, its place in the rotation, and its blocks in order. */
@Entity
@Table(name = "session_plan")
public class SessionPlanEntity {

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

    @Column(name = "rotation_order", nullable = false)
    // Its place in the rotation isn't the plan itself: moving it doesn't change its version, so a
    // plan opened before a reorder still saves.
    @org.hibernate.annotations.OptimisticLock(excluded = true)
    private int rotationOrder;

    @ElementCollection
    @CollectionTable(name = "plan_block", joinColumns = @JoinColumn(name = "session_plan_id"))
    @OrderColumn(name = "position")
    private List<PlanBlock> blocks = new ArrayList<>();

    /** For JPA. */
    protected SessionPlanEntity() {
    }

    public SessionPlanEntity(String name, int rotationOrder, List<PlanBlock> blocks) {
        this.rotationOrder = rotationOrder;
        update(name, blocks);
    }

    public final void update(String name, List<PlanBlock> blocks) {
        this.name = name;
        this.blocks.clear();
        this.blocks.addAll(blocks);
    }

    public void moveTo(int rotationOrder) {
        this.rotationOrder = rotationOrder;
    }

    /** Archived (builder note 33): out of the lists and recommendations, kept whole to restore. */
    @Column(nullable = false)
    private boolean archived;

    /** The engine's plan. Its id is this row's id as text; its position is the rotation order. */
    public SessionPlan toEngine() {
        return new SessionPlan(String.valueOf(id), name, rotationOrder, blocks.stream().map(PlanBlock::toEngine).toList());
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

    public int getRotationOrder() {
        return rotationOrder;
    }

    public List<PlanBlock> getBlocks() {
        return List.copyOf(blocks);
    }
}
