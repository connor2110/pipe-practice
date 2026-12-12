package io.github.connor2110.pipepractice.api.account;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pipers who signed up, and how much they use Birl (builder note 57; Connor, 11 Dec 2026: "i'd like
 * to be able to see the user signups and their activity"), for the Admin tab. The admin's alone
 * ({@link Admins}), and read-only. It reads across accounts, so it's plain SQL, not the account
 * filter, and only counts and days: never which tunes a piper has, their notes, plans or what they
 * played, and nothing that leads into a piper's data. One grouped query, newest sign-up first.
 *
 * <p>The privacy notice doesn't yet say Connor looks at this, so it's off unless BIRL_ADMIN_PIPERS
 * is set (a 404 till then), and isn't to be set on the live site until the notice says so
 * (builder note 57).
 */
@RestController
@RequestMapping("/admin/pipers")
class PipersAdminController {

    /** Days and months are UK ones, as everywhere in Birl. */
    private static final ZoneId UK = ZoneId.of("Europe/London");

    /** The table's first rows; "Show all" asks for the rest, up to {@link #ALL}. */
    static final int FIRST = 6;
    static final int ALL = 500;

    private final JdbcTemplate jdbc;
    private final Admins admins;
    private final int allowance;
    private final List<Long> demo;
    private final boolean on;

    /**
     * @param allowance the assistant's monthly messages, for "out of"
     * @param demo BIRL_DEMO_ACCOUNTS: account numbers left out of the figures and the table (the
     *     demo account, which isn't a piper's), comma-separated; unset, none
     */
    PipersAdminController(JdbcTemplate jdbc, Admins admins,
            @Value("${BIRL_ASSISTANT_MONTHLY_MESSAGES:100}") int allowance, @Value("${BIRL_DEMO_ACCOUNTS:}") String demo,
            @Value("${BIRL_ADMIN_PIPERS:false}") boolean on) {
        this.on = on;
        this.jdbc = jdbc;
        this.admins = admins;
        this.allowance = allowance;
        this.demo = Arrays.stream(demo.split(",")).map(String::strip).filter(id -> id.matches("[0-9]{1,18}"))
                .map(Long::valueOf).toList();
    }

    /** The four figures, all pipers together. */
    record Figures(long signedUp, long newThisWeek, long practisedThisWeek, long assistantMessagesThisMonth) {
    }

    /**
     * One piper's row: counts and days only.
     *
     * @param email null when Apple hid it behind a relay address ("Hidden by Apple" in the app)
     * @param lastPractised the last night with a tune played; null for never
     */
    record Piper(String name, String email, boolean emailHidden, LocalDate signedUp, String service,
            LocalDate lastPractised, int nightsLastFourWeeks, int tunes, int assistantMessages) {
    }

    record PipersBody(Figures figures, int allowance, List<Piper> pipers, boolean more) {
    }

    @GetMapping
    PipersBody pipers(@RequestParam(defaultValue = "false") boolean all) {
        if (!on) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND);
        }
        admins.require();
        LocalDate today = LocalDate.now(UK);
        LocalDate month = today.withDayOfMonth(1);
        Long[] left = demo.toArray(Long[]::new);
        String notDemo = left.length == 0 ? "" : " AND a.id <> ALL (?)";
        Object[] leftOut = left.length == 0 ? new Object[0] : new Object[] {left};

        Figures figures = jdbc.queryForObject("""
                SELECT count(*),
                       count(*) FILTER (WHERE (a.created_at AT TIME ZONE 'Europe/London')::date > ?::date - 7),
                       (SELECT count(DISTINCT s.account_id) FROM practice_session s
                         JOIN account x ON x.id = s.account_id AND x.provider IS NOT NULL
                        WHERE s.date > ?::date - 7 AND s.date <= ? AND EXISTS (SELECT 1 FROM played_item i
                              JOIN played_tune t ON t.played_item_id = i.id WHERE i.practice_session_id = s.id AND t.played)
                          %s),
                       (SELECT coalesce(sum(m.messages), 0) FROM assistant_month m
                         JOIN account x ON x.id = m.account_id AND x.provider IS NOT NULL WHERE m.month = ? %s)
                FROM account a WHERE a.provider IS NOT NULL%s"""
                        .formatted(notDemo.replace("a.id", "x.id"), notDemo.replace("a.id", "x.id"), notDemo),
                (row, i) -> new Figures(row.getLong(1), row.getLong(2), row.getLong(3), row.getLong(4)),
                args(new Object[] {today, today, today}, leftOut, new Object[] {month}, leftOut, leftOut));

        int limit = all ? ALL : FIRST;
        List<Piper> pipers = jdbc.query("""
                SELECT a.name, a.email, a.provider, (a.created_at AT TIME ZONE 'Europe/London')::date,
                       p.last_practised, coalesce(p.nights, 0), coalesce(t.tunes, 0), coalesce(m.messages, 0)
                FROM account a
                LEFT JOIN (SELECT s.account_id, max(s.date) AS last_practised,
                                  count(DISTINCT s.date) FILTER (WHERE s.date > ?::date - 28) AS nights
                           FROM practice_session s
                           WHERE s.date <= ? AND EXISTS (SELECT 1 FROM played_item i JOIN played_tune t ON t.played_item_id = i.id
                                         WHERE i.practice_session_id = s.id AND t.played)
                           GROUP BY s.account_id) p ON p.account_id = a.id
                LEFT JOIN (SELECT account_id, count(*) AS tunes FROM tune WHERE NOT archived AND NOT deleted
                           GROUP BY account_id) t ON t.account_id = a.id
                LEFT JOIN assistant_month m ON m.account_id = a.id AND m.month = ?
                WHERE a.provider IS NOT NULL%s
                ORDER BY a.created_at DESC, a.id DESC
                LIMIT ?""".formatted(notDemo),
                (row, i) -> {
                    String email = row.getString(2);
                    boolean hidden = email != null && email.toLowerCase(java.util.Locale.ROOT).endsWith("@privaterelay.appleid.com");
                    return new Piper(row.getString(1), hidden ? null : email, hidden, row.getObject(4, LocalDate.class),
                            "APPLE".equals(row.getString(3)) ? "Apple" : "Google", row.getObject(5, LocalDate.class),
                            row.getInt(6), row.getInt(7), row.getInt(8));
                },
                args(new Object[] {today, today, month}, leftOut, new Object[] {limit + 1}));
        boolean more = pipers.size() > limit;
        return new PipersBody(figures, allowance, more ? pipers.subList(0, limit) : pipers, more);
    }

    private static Object[] args(Object[]... parts) {
        return Arrays.stream(parts).flatMap(Arrays::stream).toArray();
    }
}
