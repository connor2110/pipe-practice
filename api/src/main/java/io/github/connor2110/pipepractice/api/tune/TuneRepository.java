package io.github.connor2110.pipepractice.api.tune;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TuneRepository extends JpaRepository<TuneEntity, Long> {

    /**
     * The current account's tune with this id, by a query, so AccountScope's account
     * restriction always applies (a lookup by id alone might not): another piper's is not found.
     */
    Optional<TuneEntity> findOneById(Long id);

    /**
     * Every tune in the order it was added. The engine uses the repertoire's order as its final
     * tie-break, so it must be stable.
     */
    List<TuneEntity> findAllByArchivedFalseOrderById();

    /** The archived tunes, for "Archived". */
    List<TuneEntity> findAllByArchivedTrueOrderByName();
}
