package io.github.connor2110.pipepractice.api.assistant;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProposalRepository extends JpaRepository<ProposalEntity, UUID> {

    /** The current account's proposal with this id, by a query (AccountScope applies): another piper's isn't found. */
    Optional<ProposalEntity> findOneById(UUID id);
}
