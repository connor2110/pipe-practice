package io.github.connor2110.pipepractice.api.feedback;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.TenantId;

/** What a piper wrote to Connor from Settings (builder note 63; migration V28). */
@Entity
@Table(name = "feedback")
public class FeedbackEntity {

    /** Whose it is: given and checked by Hibernate, from the current account (AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private String words;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    @Column(name = "app_version", updatable = false)
    private String appVersion;

    /** For JPA. */
    protected FeedbackEntity() {
    }

    FeedbackEntity(String words, String appVersion, Instant sentAt) {
        this.words = words;
        this.appVersion = appVersion;
        this.sentAt = sentAt;
    }

    public Long getId() {
        return id;
    }
}
