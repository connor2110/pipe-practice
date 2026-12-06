package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.engine.log.LoggedSession;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.hibernate.annotations.TenantId;

/** One practice session in the log. */
@Entity
@Table(name = "practice_session")
public class PracticeSessionEntity {

    /** Whose it is (migration V16): given and checked by Hibernate, from the current account (AccountScope). */
    @TenantId
    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    /** What a new item holds: an optional fixed set and its tunes. */
    public record NewItem(Long fixedSetId, List<PlayedTuneValue> tunes) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "date", nullable = false)
    private LocalDate date;

    @Column(name = "length_minutes")
    private Integer lengthMinutes;

    @Column(name = "session_plan_id")
    private Long sessionPlanId;

    /** The app's key for the start of this session, so a repeated start finds it; may be null. */
    @Column(name = "start_key", length = 64)
    private String startKey;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<PlayedItemEntity> items = new ArrayList<>();

    /** For JPA. */
    protected PracticeSessionEntity() {
    }

    public PracticeSessionEntity(LocalDate date, Integer lengthMinutes, Long sessionPlanId) {
        this(date, lengthMinutes, sessionPlanId, null);
    }

    public PracticeSessionEntity(LocalDate date, Integer lengthMinutes, Long sessionPlanId, String startKey) {
        this.date = date;
        this.lengthMinutes = lengthMinutes;
        this.sessionPlanId = sessionPlanId;
        this.startKey = startKey;
    }

    /**
     * Replaces the items, numbering them in order. Existing rows are changed in place rather than
     * deleted and added again, which would clash on (session, position) before the delete ran.
     */
    public void replaceItems(List<NewItem> newItems) {
        while (items.size() > newItems.size()) {
            items.removeLast();
        }
        for (int i = 0; i < newItems.size(); i++) {
            NewItem item = newItems.get(i);
            if (i < items.size()) {
                items.get(i).replace(item.fixedSetId(), item.tunes());
            } else {
                items.add(new PlayedItemEntity(this, i, item.fixedSetId(), item.tunes()));
            }
        }
    }

    /** Ticks (or unticks) one tune: what logging as you go does. */
    public void markPlayed(int itemIndex, int tuneIndex, boolean played) {
        if (itemIndex < 0 || itemIndex >= items.size()) {
            throw new IllegalArgumentException("This session has no item " + itemIndex);
        }
        items.get(itemIndex).markPlayed(tuneIndex, played);
    }

    /** The engine's view: the plan id, like every id, as text. */
    public LoggedSession toEngine() {
        return new LoggedSession(date, Optional.ofNullable(sessionPlanId).map(String::valueOf),
                items.stream().filter(item -> !item.getTunes().isEmpty()).map(PlayedItemEntity::toEngine).toList());
    }

    public Long getId() {
        return id;
    }

    public LocalDate getDate() {
        return date;
    }

    public Integer getLengthMinutes() {
        return lengthMinutes;
    }

    public Long getSessionPlanId() {
        return sessionPlanId;
    }

    public List<PlayedItemEntity> getItems() {
        return List.copyOf(items);
    }
}
