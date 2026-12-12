package io.github.connor2110.pipepractice.api.account;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A piper's own data, to download and to delete (DESIGN.md, "Account, in Settings"; the privacy
 * notice's rights to see and to delete). Both read and remove by the account directly, owned table
 * by owned table, so nothing of the account is missed and nothing of another's is touched.
 */
@Service
public class AccountData {

    private final JdbcTemplate jdbc;

    AccountData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Everything kept for the account, as one JSON document: the account, settings and usual
     * lengths, the dates to be ready for, tunes, fixed sets with their tunes, own formats with their slots, plans with their
     * blocks, the log with its items and tunes, the assistant's proposals and monthly counts, and any tune lists shared. PostgreSQL writes it (to_jsonb), so every
     * column is there as stored; the account's id is left out of each row.
     */
    @Transactional(readOnly = true)
    public String asJson(long account) {
        String sql = EVERYTHING.replace("?1", "?");
        // Every placeholder is the account.
        Object[] accounts = repeat(account, (int) sql.chars().filter(c -> c == '?').count());
        return jdbc.queryForObject(sql, String.class, accounts);
    }

    /** The document's query; each ?1 is the account. */
    private static final String EVERYTHING = """
                SELECT jsonb_pretty(jsonb_build_object(
                  'account', (SELECT to_jsonb(a) - 'id' FROM account a WHERE a.id = ?1),
                  'settings', (SELECT to_jsonb(s) - 'id' - 'account_id' FROM settings s WHERE s.account_id = ?1),
                  'usualLengths', (SELECT coalesce(jsonb_agg(to_jsonb(u) - 'id' - 'account_id' ORDER BY u.type), '[]')
                                   FROM usual_length u WHERE u.account_id = ?1),
                  'piobaireachdLengths', (SELECT coalesce(jsonb_agg(to_jsonb(p) - 'id' - 'account_id' ORDER BY p.size), '[]')
                                          FROM piobaireachd_length p WHERE p.account_id = ?1),
                  'feedback', (SELECT coalesce(jsonb_agg(to_jsonb(fb) - 'account_id' ORDER BY fb.sent_at, fb.id), '[]')
                               FROM feedback fb WHERE fb.account_id = ?1),
                  'datesToBeReadyFor', (SELECT coalesce(jsonb_agg(to_jsonb(d) - 'account_id' ORDER BY d.day, d.id), '[]')
                                        FROM ready_date d WHERE d.account_id = ?1),
                  'tunes', (SELECT coalesce(jsonb_agg(to_jsonb(t) - 'account_id' ORDER BY t.id), '[]')
                            FROM tune t WHERE t.account_id = ?1),
                  'fixedSets', (SELECT coalesce(jsonb_agg(to_jsonb(f) - 'account_id'
                                  || jsonb_build_object('tunes', (SELECT coalesce(jsonb_agg(ft.tune_id ORDER BY ft.position), '[]')
                                                                  FROM fixed_set_tune ft WHERE ft.fixed_set_id = f.id))
                                  ORDER BY f.id), '[]')
                                FROM fixed_set f WHERE f.account_id = ?1),
                  'formats', (SELECT coalesce(jsonb_agg(to_jsonb(fo) - 'account_id'
                                || jsonb_build_object('slots', (SELECT coalesce(jsonb_agg(fs.type ORDER BY fs.position), '[]')
                                                                FROM format_slot fs WHERE fs.format_id = fo.id))
                                ORDER BY fo.id), '[]')
                              FROM format fo WHERE fo.account_id = ?1),
                  'sessionPlans', (SELECT coalesce(jsonb_agg(to_jsonb(sp) - 'account_id'
                                     || jsonb_build_object('blocks', (SELECT coalesce(jsonb_agg(to_jsonb(b) - 'session_plan_id' ORDER BY b.position), '[]')
                                                                      FROM plan_block b WHERE b.session_plan_id = sp.id))
                                     ORDER BY sp.rotation_order), '[]')
                                   FROM session_plan sp WHERE sp.account_id = ?1),
                  'log', (SELECT coalesce(jsonb_agg(to_jsonb(ps) - 'account_id'
                            || jsonb_build_object('items', (SELECT coalesce(jsonb_agg(to_jsonb(pi) - 'practice_session_id'
                                  || jsonb_build_object('tunes', (SELECT coalesce(jsonb_agg(to_jsonb(pt) - 'played_item_id' ORDER BY pt.position), '[]')
                                                                  FROM played_tune pt WHERE pt.played_item_id = pi.id))
                                  ORDER BY pi.position), '[]')
                                FROM played_item pi WHERE pi.practice_session_id = ps.id))
                            ORDER BY ps.date, ps.id), '[]')
                          FROM practice_session ps WHERE ps.account_id = ?1),
                  'assistantProposals', (SELECT coalesce(jsonb_agg(to_jsonb(ap) - 'account_id' ORDER BY ap.created_at), '[]')
                                         FROM assistant_proposal ap WHERE ap.account_id = ?1),
                  'assistantMonths', (SELECT coalesce(jsonb_agg(to_jsonb(am) - 'account_id' ORDER BY am.month), '[]')
                                      FROM assistant_month am WHERE am.account_id = ?1),
                  'sharedTuneLists', (SELECT coalesce(jsonb_agg(to_jsonb(sl) - 'account_id' - 'pdf'
                                        || jsonb_build_object('pdf', encode(sl.pdf, 'base64')) ORDER BY sl.shared_at), '[]')
                                      FROM shared_tune_list sl WHERE sl.account_id = ?1)
                ))
                """;

    /**
     * Removes the account and everything of it, for good: the log first, then plans, sets,
     * formats and tunes (which the log and plans refer to), then settings and the account. The
     * piper's sign-in sessions on other phones then find no account, and are ended (AccountGone).
     * Backups keep it until they expire, as the privacy notice says.
     */
    @Transactional
    public void delete(long account) {
        for (String table : new String[] {"practice_session", "session_plan", "fixed_set", "format", "tune", "settings",
                "usual_length", "piobaireachd_length", "ready_date", "feedback"}) {
            jdbc.update("DELETE FROM " + table + " WHERE account_id = ?", account);
        }
        jdbc.update("DELETE FROM account WHERE id = ?", account);
    }

    private static Object[] repeat(long value, int times) {
        Object[] values = new Object[times];
        java.util.Arrays.fill(values, value);
        return values;
    }
}
