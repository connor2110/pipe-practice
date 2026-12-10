package io.github.connor2110.pipepractice.api.assistant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.TenantId;

/** A change the assistant proposed, kept until the piper confirms it (V18). */
@Entity
@Table(name = "assistant_proposal")
public class ProposalEntity {

    @Id
    private UUID id;

    /** Whose it is (V16, AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Column(nullable = false)
    private String kind;

    @Column(nullable = false)
    private String payload;

    private String made;

    /** What it was, in a line, for the assistant on later messages (V23); null for one made before. */
    private String summary;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "applied_at")
    private Instant appliedAt;

    @Column(name = "undone_at")
    private Instant undoneAt;

    /** For JPA. */
    protected ProposalEntity() {
    }

    ProposalEntity(String kind, String payload, String summary) {
        this.id = UUID.randomUUID();
        this.kind = kind;
        this.payload = payload;
        this.summary = summary.length() > 600 ? summary.substring(0, 597) + "..." : summary;
    }

    public String getSummary() {
        return summary;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }

    void applied(String made) {
        this.made = made;
        this.appliedAt = Instant.now();
    }

    void undone() {
        this.undoneAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getKind() {
        return kind;
    }

    public String getPayload() {
        return payload;
    }

    public String getMade() {
        return made;
    }

    public boolean isApplied() {
        return appliedAt != null;
    }

    public boolean isUndone() {
        return undoneAt != null;
    }
}
