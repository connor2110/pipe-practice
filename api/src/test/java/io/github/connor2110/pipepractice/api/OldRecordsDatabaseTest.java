package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.connor2110.pipepractice.api.account.CurrentAccount;
import io.github.connor2110.pipepractice.api.assistant.OldProposals;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.session.jdbc.JdbcIndexedSessionRepository;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Things that would only grow (builder note 53, B): the assistant's proposals are cleared after 90
 * days (Connor, 11 Dec 2026), and Undo on a cleared one says so plainly; expired sign-in sessions
 * are cleared by Spring Session's own job, which is scheduled. All data is made up.
 */
@DatabaseTest
class OldRecordsDatabaseTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OldProposals oldProposals;

    @Autowired
    private JdbcIndexedSessionRepository sessions;

    @Autowired
    private java.util.List<ScheduledTaskHolder> scheduled;

    @BeforeEach
    void empty() {
        Tables.empty(jdbc);
        jdbc.update("DELETE FROM spring_session");
    }

    private UUID proposal(int daysAgo, boolean applied) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO assistant_proposal (id, account_id, kind, payload, made, created_at, applied_at)
                VALUES (?, ?, 'ADD_TUNES', '{"tunes": [], "alreadyHave": []}', ?, now() - make_interval(days => ?), ?)""",
                id, CurrentAccount.FIRST, applied ? "[]" : null, daysAgo, applied ? java.sql.Timestamp.valueOf("2026-09-01 20:00:00") : null);
        return id;
    }

    @Test
    void proposalsOlderThan90DaysAreClearedWhateverTheirState() {
        UUID oldApplied = proposal(91, true);
        UUID oldPending = proposal(120, false);
        UUID recent = proposal(89, true);

        assertThat(oldProposals.clear()).isEqualTo(2);

        assertThat(jdbc.queryForList("SELECT id FROM assistant_proposal", UUID.class)).containsExactly(recent);
        assertThat(mvc.post().uri("/assistant/proposals/" + oldApplied + "/undo").exchange())
                .hasStatus(HttpStatus.NOT_FOUND).bodyJson().extractingPath("$.detail")
                .isEqualTo("That proposal isn't here any more: Birl keeps the assistant's proposals for 90 days.");
        assertThat(mvc.post().uri("/assistant/proposals/" + oldPending + "/apply").contentType("application/json").content("{}")
                .exchange()).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void expiredSignInSessionsAreClearedOnASchedule() {
        long now = System.currentTimeMillis();
        jdbc.update("INSERT INTO spring_session VALUES ('made-up-old-0000-0000-000000000000', 'made-up-sid-old-0000-000000000000', ?, ?, 60, ?, NULL)",
                now - 7_200_000, now - 7_200_000, now - 3_600_000);
        jdbc.update("INSERT INTO spring_session VALUES ('made-up-new-0000-0000-000000000000', 'made-up-sid-new-0000-000000000000', ?, ?, 60, ?, NULL)",
                now, now, now + 3_600_000);

        sessions.cleanUpExpiredSessions();

        assertThat(jdbc.queryForList("SELECT trim(primary_id) FROM spring_session", String.class))
                .containsExactly("made-up-new-0000-0000-000000000000");
        // And Spring Session runs that itself: since 3.0 the repository has its own scheduler, on its
        // cleanupCron (every minute unless set to "-", which turns it off), outside Spring's task list.
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(sessions, "cleanupCron"))
                .isEqualTo("0 * * * * *");
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(sessions, "taskScheduler")).isNotNull();
        // Ours is on Spring's list, nightly.
        String tasks = scheduled.stream().flatMap(holder -> holder.getScheduledTasks().stream())
                .map(task -> task.getTask().toString()).toList().toString();
        assertThat(tasks).contains("OldProposals.clear");
    }
}
