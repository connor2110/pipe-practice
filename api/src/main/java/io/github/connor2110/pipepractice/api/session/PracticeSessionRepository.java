package io.github.connor2110.pipepractice.api.session;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PracticeSessionRepository extends JpaRepository<PracticeSessionEntity, Long> {

    /**
     * The current account's practicesession with this id, by a query, so AccountScope's account
     * restriction always applies (a lookup by id alone might not): another piper's is not found.
     */
    Optional<PracticeSessionEntity> findOneById(Long id);

    /** The log up to and including a date, oldest first; sessions on one date in the order logged. */
    List<PracticeSessionEntity> findAllByDateLessThanEqualOrderByDateAscIdAsc(LocalDate date);

    List<PracticeSessionEntity> findAllByDateBetweenOrderByDateAscIdAsc(LocalDate from, LocalDate to);

    /** The session started with this key, if there is one. */
    Optional<PracticeSessionEntity> findByStartKey(String startKey);

    /*
     * The counts start from the session, which has the account (AccountScope), not from its items,
     * which don't (builder note 50): only this piper's log is counted. Before, they counted every
     * piper's, harmlessly, as a log can only hold its own piper's tunes and sets.
     */
    @Query("SELECT COUNT(t) FROM PracticeSessionEntity s JOIN s.items i JOIN i.tunes t WHERE t.tuneId = :tuneId")
    long timesLogged(@Param("tuneId") long tuneId);

    @Query("SELECT COUNT(i) FROM PracticeSessionEntity s JOIN s.items i WHERE i.fixedSetId = :fixedSetId")
    long timesSetLogged(@Param("fixedSetId") long fixedSetId);

    /** Whether the log has this tune in it, played or not. */
    default boolean hasPlayedTune(long tuneId) {
        return timesLogged(tuneId) > 0;
    }

    default boolean hasPlayedFixedSet(long fixedSetId) {
        return timesSetLogged(fixedSetId) > 0;
    }
}
