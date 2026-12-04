package io.github.connor2110.pipepractice.api.fixedset;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FixedSetRepository extends JpaRepository<FixedSetEntity, Long> {

    /** In the order added: the engine's final tie-break between sets. */
    List<FixedSetEntity> findAllByOrderById();

    /** The names of the sets this tune is in. */
    @Query("SELECT DISTINCT s.name FROM FixedSetEntity s JOIN s.tuneIds t WHERE t = :tuneId ORDER BY s.name")
    List<String> namesContainingTune(@Param("tuneId") long tuneId);
}
