package io.github.connor2110.pipepractice.api.assistant;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProposalRepository extends JpaRepository<ProposalEntity, UUID> {

    /** The current account's proposal with this id, by a query (AccountScope applies): another piper's isn't found. */
    Optional<ProposalEntity> findOneById(UUID id);

    /**
     * The same, its row locked until the transaction ends, so two yeses (a double-click, a retry)
     * can't both apply it: the second waits, then finds it applied.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProposalEntity p WHERE p.id = :id")
    Optional<ProposalEntity> findLocked(@Param("id") UUID id);
}
