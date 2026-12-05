package io.github.connor2110.pipepractice.api.session;

import io.github.connor2110.pipepractice.engine.log.PlayedItem;
import io.github.connor2110.pipepractice.engine.log.PlayedTune;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/** An item of a logged session: tunes played together, or a fixed set, each tune played or not. */
@Entity
@Table(name = "played_item")
public class PlayedItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "practice_session_id")
    private PracticeSessionEntity session;

    /** Its place in the session, kept by the session (see {@link PracticeSessionEntity#replaceItems}). */
    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "fixed_set_id")
    private Long fixedSetId;

    @ElementCollection
    @CollectionTable(name = "played_tune", joinColumns = @JoinColumn(name = "played_item_id"))
    @OrderColumn(name = "position")
    private List<PlayedTuneValue> tunes = new ArrayList<>();

    /** For JPA. */
    protected PlayedItemEntity() {
    }

    PlayedItemEntity(PracticeSessionEntity session, int position, Long fixedSetId, List<PlayedTuneValue> tunes) {
        this.session = session;
        this.position = position;
        this.fixedSetId = fixedSetId;
        this.tunes.addAll(tunes);
    }

    /** The engine's log entry: a fixed set, or tunes played together. Ids are the rows' ids as text. */
    PlayedItem toEngine() {
        List<PlayedTune> played = tunes.stream()
                .map(tune -> new PlayedTune(String.valueOf(tune.getTuneId()), tune.isPlayed()))
                .toList();
        return fixedSetId == null
                ? new PlayedItem.TunesPlayed(played)
                : new PlayedItem.FixedSetPlayed(String.valueOf(fixedSetId), played);
    }

    void replace(Long fixedSetId, List<PlayedTuneValue> tunes) {
        this.fixedSetId = fixedSetId;
        this.tunes.clear();
        this.tunes.addAll(tunes);
    }

    void markPlayed(int tuneIndex, boolean played) {
        if (tuneIndex < 0 || tuneIndex >= tunes.size()) {
            throw new IllegalArgumentException("Item " + position + " has no tune " + tuneIndex);
        }
        tunes.get(tuneIndex).markPlayed(played);
    }

    public int getPosition() {
        return position;
    }

    public Long getFixedSetId() {
        return fixedSetId;
    }

    public List<PlayedTuneValue> getTunes() {
        return List.copyOf(tunes);
    }
}
