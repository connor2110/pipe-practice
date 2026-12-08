package io.github.connor2110.pipepractice.api.fixedset;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FixedSetRepository extends JpaRepository<FixedSetEntity, Long> {

    /**
     * The current account's fixedset with this id, by a query, so AccountScope's account
     * restriction always applies (a lookup by id alone might not): another piper's is not found.
     */
    Optional<FixedSetEntity> findOneById(Long id);

    /** In the order added: the engine's final tie-break between sets. */
    List<FixedSetEntity> findAllByArchivedFalseOrderById();

    /** The archived sets, for "Archived". */
    List<FixedSetEntity> findAllByArchivedTrueOrderByName();

    /** The sets this tune is in. */
    @Query("SELECT DISTINCT s FROM FixedSetEntity s JOIN s.tuneIds t WHERE t = :tuneId ORDER BY s.id")
    List<FixedSetEntity> containingTune(@Param("tuneId") long tuneId);
}
