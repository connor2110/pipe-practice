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

    /**
     * The log up to and including a date, oldest first; sessions on one date in the order logged.
     * In two queries whatever its length: the sessions with their items, then those items with their
     * tunes. Loaded a session and an item at a time, Tonight took about 9 statements a night logged,
     * 9,008 for 1,000 nights (builder note 50; HistoryTimingDatabaseTest). Not one query: fetching
     * both lists together repeats each item once per tune.
     */
    default List<PracticeSessionEntity> findAllByDateLessThanEqualOrderByDateAscIdAsc(LocalDate date) {
        return withTunes(sessionsUpTo(date));
    }

    /** The sessions between two dates, inclusive, as above. */
    default List<PracticeSessionEntity> findAllByDateBetweenOrderByDateAscIdAsc(LocalDate from, LocalDate to) {
        return withTunes(sessionsBetween(from, to));
    }

    @Query("""
            SELECT s FROM PracticeSessionEntity s LEFT JOIN FETCH s.items i
            WHERE s.date <= :date ORDER BY s.date, s.id, i.position""")
    List<PracticeSessionEntity> sessionsUpTo(@Param("date") LocalDate date);

    @Query("""
            SELECT s FROM PracticeSessionEntity s LEFT JOIN FETCH s.items i
            WHERE s.date BETWEEN :from AND :to ORDER BY s.date, s.id, i.position""")
    List<PracticeSessionEntity> sessionsBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** These sessions' items, with their tunes: loads the tunes onto the items already in hand. */
    @Query("SELECT DISTINCT i FROM PlayedItemEntity i LEFT JOIN FETCH i.tunes WHERE i.session IN :sessions")
    List<PlayedItemEntity> itemsWithTunes(@Param("sessions") List<PracticeSessionEntity> sessions);

    private List<PracticeSessionEntity> withTunes(List<PracticeSessionEntity> sessions) {
        if (!sessions.isEmpty()) {
            itemsWithTunes(sessions);
        }
        return sessions;
    }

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
