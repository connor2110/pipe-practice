package io.github.connor2110.pipepractice.api.format;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormatRepository extends JpaRepository<FormatEntity, Long> {

    /**
     * The current account's format with this id, by a query, so AccountScope's account
     * restriction always applies (a lookup by id alone might not): another piper's is not found.
     */
    Optional<FormatEntity> findOneById(Long id);

    List<FormatEntity> findAllByArchivedFalseOrderById();

    /** The archived formats, for "Archived". */
    List<FormatEntity> findAllByArchivedTrueOrderByName();
}
