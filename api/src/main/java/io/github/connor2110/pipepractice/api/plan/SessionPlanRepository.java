package io.github.connor2110.pipepractice.api.plan;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SessionPlanRepository extends JpaRepository<SessionPlanEntity, Long> {

    /**
     * The current account's sessionplan with this id, by a query, so AccountScope's account
     * restriction always applies (a lookup by id alone might not): another piper's is not found.
     */
    Optional<SessionPlanEntity> findOneById(Long id);

    /** The plans in rotation order. */
    List<SessionPlanEntity> findAllByArchivedFalseOrderByRotationOrder();

    /** The archived plans, for "Archived". */
    List<SessionPlanEntity> findAllByArchivedTrueOrderByName();

    @Query("SELECT COALESCE(MAX(p.rotationOrder), 0) FROM SessionPlanEntity p")
    int lastRotationOrder();

    @Query("SELECT DISTINCT p.name FROM SessionPlanEntity p JOIN p.blocks b WHERE b.formatId = :formatId AND p.archived = false ORDER BY p.name")
    List<String> namesUsingFormat(@Param("formatId") String formatId);

    @Query("SELECT DISTINCT p.name FROM SessionPlanEntity p JOIN p.blocks b WHERE b.fixedSetId = :fixedSetId AND p.archived = false ORDER BY p.name")
    List<String> namesUsingFixedSet(@Param("fixedSetId") long fixedSetId);
}
