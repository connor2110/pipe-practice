package io.github.connor2110.pipepractice.api.settings;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** The current account's dates to be ready for (scoped by AccountScope, like every owned table). */
public interface ReadyDateRepository extends JpaRepository<ReadyDateEntity, Long> {

    /** Soonest first; two on the same day by name. */
    List<ReadyDateEntity> findAllByOrderByDayAscNameAscIdAsc();

    /** A query, so another piper's date isn't found. */
    Optional<ReadyDateEntity> findOneById(Long id);

    /**
     * Puts the date in charge in the settings row's old columns, for the release before several
     * dates and an app that hasn't reloaded (migration V27). By the row's id, and without touching
     * its version, so a save on the Practice tab isn't refused because a date changed.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE settings SET target_date = :day, target_name = :name WHERE id = :id", nativeQuery = true)
    void fillOldColumns(Long id, LocalDate day, String name);
}
