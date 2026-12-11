package io.github.connor2110.pipepractice.api.assistant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The assistant's proposals are kept 90 days, whatever became of them (builder note 53, B; Connor,
 * 11 Dec 2026: "90 days fine"): every piper's older ones are cleared each night, so the table
 * doesn't only grow. Undo on a cleared one is refused plainly (Proposals). The data download has
 * whatever is still kept.
 */
@Component
@EnableScheduling
public class OldProposals {

    private static final Logger LOG = LoggerFactory.getLogger(OldProposals.class);

    /** How long a proposal is kept. */
    public static final int DAYS = 90;

    private final JdbcTemplate jdbc;

    OldProposals(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Clears every piper's proposals older than {@link #DAYS}; how many went. 04:40 UK time, nightly. */
    @Scheduled(cron = "0 40 4 * * *", zone = "Europe/London")
    @Transactional
    public int clear() {
        int cleared = jdbc.update("DELETE FROM assistant_proposal WHERE created_at < now() - make_interval(days => ?)", DAYS);
        // Only the count: nothing of what they held goes in the technical log.
        LOG.info("Cleared {} assistant proposals older than {} days", cleared, DAYS);
        return cleared;
    }
}
