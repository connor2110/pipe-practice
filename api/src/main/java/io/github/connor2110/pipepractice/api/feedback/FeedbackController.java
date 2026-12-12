package io.github.connor2110.pipepractice.api.feedback;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.account.Admins;
import io.github.connor2110.pipepractice.api.account.CurrentAccount;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Send Feedback, from Settings (builder note 63; DESIGN.md, "Send Feedback"). A piper sends a few
 * words, which go with their account (so Connor sees their name and email and can reply) and the
 * app's version, and nothing from their tunes or log. Nothing goes to the assistant or anywhere
 * outside Birl, and no email is sent: Connor reads it in the Admin tab and marks each one done.
 * The words are only ever shown as plain text.
 *
 * <p>It keeps something new about a piper, so it's off (a 404) unless BIRL_FEEDBACK is set, and isn't
 * to be set on the live site until the privacy notice says Birl keeps it (builder note 63), as with
 * the Admin tab's pipers (BIRL_ADMIN_PIPERS).
 */
@RestController
class FeedbackController {

    /** The longest feedback, in characters. */
    static final int MAX_WORDS = 2000;
    /** A piper's feedback a day (UK days), its own limit beside the general one. */
    static final int PER_DAY = 5;
    private static final ZoneId UK = ZoneId.of("Europe/London");

    /**
     * @param words what the piper wrote: not blank, at most 2,000 characters
     * @param appVersion the app's version, as the app knows it; optional, cut to 40 characters
     */
    record FeedbackRequest(String words, String appVersion) {
    }

    record Sent(long id) {
    }

    /** One for Connor to read: who sent it (to reply), when, from which version, and the words. */
    record FeedbackRow(long id, String name, String email, Instant sentAt, String appVersion, String words) {
    }

    /** The feedback still to read, newest first, and how many that is. */
    record FeedbackList(int unread, List<FeedbackRow> feedback) {
    }

    private final FeedbackRepository feedback;
    private final JdbcTemplate jdbc;
    private final Admins admins;
    private final CurrentAccount current;
    private final boolean on;
    private final Clock clock;

    @Autowired
    FeedbackController(FeedbackRepository feedback, JdbcTemplate jdbc, Admins admins, CurrentAccount current,
            @Value("${BIRL_FEEDBACK:false}") boolean on) {
        this(feedback, jdbc, admins, current, on, Clock.system(UK));
    }

    FeedbackController(FeedbackRepository feedback, JdbcTemplate jdbc, Admins admins, CurrentAccount current, boolean on,
            Clock clock) {
        this.feedback = feedback;
        this.jdbc = jdbc;
        this.admins = admins;
        this.current = current;
        this.on = on;
        this.clock = clock;
    }

    /** Off unless BIRL_FEEDBACK is set: as if it weren't there. */
    private void requireOn() {
        if (!on) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping("/feedback")
    @Transactional
    ResponseEntity<Sent> send(@RequestBody FeedbackRequest request) {
        requireOn();
        String words = request.words() == null ? "" : request.words().strip();
        if (words.isEmpty()) {
            throw new IllegalArgumentException("Write something to send");
        }
        if (words.length() > MAX_WORDS) {
            throw new IllegalArgumentException("Feedback can be at most " + MAX_WORDS + " characters");
        }
        // One send at a time for this piper, so two at once can't both pass the day's count (drone's
        // review of #187): their account's row is locked until this transaction ends.
        jdbc.queryForList("SELECT id FROM account WHERE id = ? FOR UPDATE", Long.class, current.id());
        Instant startOfToday = LocalDate.now(clock).atStartOfDay(UK).toInstant();
        if (feedback.countBySentAtGreaterThanEqual(startOfToday) >= PER_DAY) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "That's " + PER_DAY + " today. Send more tomorrow.");
        }
        String version = request.appVersion() == null || request.appVersion().isBlank() ? null
                : request.appVersion().strip().substring(0, Math.min(40, request.appVersion().strip().length()));
        FeedbackEntity saved = feedback.save(new FeedbackEntity(words, version, clock.instant()));
        return ResponseEntity.created(URI.create("/feedback/" + saved.getId())).body(new Sent(saved.getId()));
    }

    /** The admin's: what's still to read, from every piper, newest first. Plain SQL across accounts. */
    @GetMapping("/admin/feedback")
    FeedbackList toRead() {
        requireOn();
        admins.require();
        List<FeedbackRow> rows = jdbc.query("""
                SELECT f.id, a.name, a.email, f.sent_at, f.app_version, f.words
                FROM feedback f JOIN account a ON a.id = f.account_id
                WHERE f.read_at IS NULL
                ORDER BY f.sent_at DESC, f.id DESC""",
                (row, i) -> new FeedbackRow(row.getLong(1), row.getString(2), row.getString(3),
                        row.getTimestamp(4).toInstant(), row.getString(5), row.getString(6)));
        return new FeedbackList(rows.size(), rows);
    }

    /** The admin's: off the list, kept and marked read. */
    @PostMapping("/admin/feedback/{id}/done")
    ResponseEntity<Void> done(@PathVariable long id) {
        requireOn();
        admins.require();
        int marked = jdbc.update("UPDATE feedback SET read_at = now() WHERE id = ? AND read_at IS NULL", id);
        if (marked == 0 && jdbc.queryForObject("SELECT count(*) FROM feedback WHERE id = ?", Integer.class, id) == 0) {
            throw new NotFoundException("feedback", id);
        }
        return ResponseEntity.noContent().build();
    }
}
