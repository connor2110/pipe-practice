package io.github.connor2110.pipepractice.api.tune;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TuneRepository extends JpaRepository<TuneEntity, Long> {

    /**
     * Every tune in the order it was added. The engine uses the repertoire's order as its final
     * tie-break, so it must be stable.
     */
    List<TuneEntity> findAllByOrderById();
}
