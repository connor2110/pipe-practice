package io.github.connor2110.pipepractice.api.feedback;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;

/** The current account's feedback (scoped by AccountScope, like every owned table). */
public interface FeedbackRepository extends JpaRepository<FeedbackEntity, Long> {

    /** How many the piper has sent since this moment: the start of today, for the daily limit. */
    long countBySentAtGreaterThanEqual(Instant since);
}
