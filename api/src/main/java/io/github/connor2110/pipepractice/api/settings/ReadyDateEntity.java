package io.github.connor2110.pipepractice.api.settings;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import org.hibernate.annotations.TenantId;

/**
 * One date to be ready for: a name and a day (builder note 54; migration V27). In the 14 days up to
 * and including it, everything in rotation gets a play.
 */
@Entity
@Table(name = "ready_date")
public class ReadyDateEntity {

    /** Whose it is: given and checked by Hibernate, from the current account (AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Changed with every save: a change from an older one is refused (Versions). */
    @jakarta.persistence.Version
    private long version;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private LocalDate day;

    /** For JPA. */
    protected ReadyDateEntity() {
    }

    ReadyDateEntity(String name, LocalDate day) {
        change(name, day);
    }

    void change(String name, LocalDate day) {
        this.name = name;
        this.day = day;
    }

    public Long getId() {
        return id;
    }

    public long getVersion() {
        return version;
    }

    public String getName() {
        return name;
    }

    public LocalDate getDay() {
        return day;
    }
}
