package io.github.connor2110.pipepractice.api.session;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** One tune of a logged item, played or not. */
@Embeddable
public class PlayedTuneValue {

    @Column(name = "tune_id", nullable = false)
    private long tuneId;

    @Column(name = "played", nullable = false)
    private boolean played;

    /** For JPA. */
    protected PlayedTuneValue() {
    }

    public PlayedTuneValue(long tuneId, boolean played) {
        this.tuneId = tuneId;
        this.played = played;
    }

    void markPlayed(boolean played) {
        this.played = played;
    }

    public long getTuneId() {
        return tuneId;
    }

    public boolean isPlayed() {
        return played;
    }
}
