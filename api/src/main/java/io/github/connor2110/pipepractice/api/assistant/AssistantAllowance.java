package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.account.CurrentAccount;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Each piper's monthly message allowance (DESIGN.md, "Locking it down", 8). A message takes one
 * before Claude is asked, atomically, so two at once can't both take the last; one that never
 * reached Claude is given back. Months are UK months.
 */
@Service
public class AssistantAllowance {

    static final ZoneId UK = ZoneId.of("Europe/London");

    /**
     * @param used messages sent this month
     * @param limit messages a month
     * @param left messages left this month
     * @param startsAgain the day the count starts again
     */
    public record Allowance(int used, int limit, int left, LocalDate startsAgain) {

        static Allowance of(int used, int limit, LocalDate startsAgain) {
            return new Allowance(used, limit, Math.max(limit - used, 0), startsAgain);
        }
    }

    private final JdbcTemplate jdbc;
    private final CurrentAccount account;
    private final int limit;

    AssistantAllowance(JdbcTemplate jdbc, CurrentAccount account,
            @Value("${BIRL_ASSISTANT_MONTHLY_MESSAGES:100}") int limit) {
        this.jdbc = jdbc;
        this.account = account;
        this.limit = limit;
    }

    /** Messages a month. 0 switches the assistant off. */
    public int limit() {
        return limit;
    }

    static LocalDate thisMonth() {
        return LocalDate.now(UK).withDayOfMonth(1);
    }

    /** The piper's allowance this month. */
    public Allowance current() {
        LocalDate month = thisMonth();
        Integer used = jdbc.query("SELECT messages FROM assistant_month WHERE account_id = ? AND month = ?",
                rows -> rows.next() ? rows.getInt(1) : 0, account.id(), month);
        return Allowance.of(used == null ? 0 : used, limit, month.plusMonths(1));
    }

    /**
     * Takes one of this month's messages: the month it was taken from, or empty if none is left.
     * One statement, so it can't be raced past the limit.
     */
    public Optional<LocalDate> take() {
        if (limit <= 0) {
            return Optional.empty();
        }
        LocalDate month = thisMonth();
        Integer now = jdbc.query("""
                INSERT INTO assistant_month (account_id, month, messages) VALUES (?, ?, 1)
                ON CONFLICT (account_id, month) DO UPDATE SET messages = assistant_month.messages + 1
                WHERE assistant_month.messages < ?
                RETURNING messages
                """, rows -> rows.next() ? rows.getInt(1) : null, account.id(), month, limit);
        return now == null ? Optional.empty() : Optional.of(month);
    }

    /** Gives back a message that never reached Claude. */
    public void giveBack(LocalDate month) {
        jdbc.update("UPDATE assistant_month SET messages = messages - 1 WHERE account_id = ? AND month = ? AND messages > 0",
                account.id(), month);
    }

    /** Notes the tokens a message used, for what the assistant costs. */
    public void spent(LocalDate month, Assistant.Usage usage) {
        jdbc.update("UPDATE assistant_month SET input_tokens = input_tokens + ?, output_tokens = output_tokens + ? "
                + "WHERE account_id = ? AND month = ?", usage.inputTokens() + usage.cacheWriteTokens() + usage.cacheReadTokens(),
                usage.outputTokens(), account.id(), month);
    }
}
