package io.github.connor2110.pipepractice.api.account;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pipers' accounts (V16): finding or making one at sign-in, and reading one. Signing up and
 * signing in are the same step (DESIGN.md, "Sign-in and account").
 */
@Service
public class Accounts {

    /** An account, as Settings shows it. */
    public record Account(long id, String provider, String email, String name) {
    }

    /** The email is already a piper's, through the other service: DESIGN.md says which, and offers it. */
    public static final class SignedUpTheOtherWay extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private final String provider;

        SignedUpTheOtherWay(String provider) {
            super("Signed up with " + provider);
            this.provider = provider;
        }

        /** "GOOGLE" or "APPLE". */
        public String provider() {
            return provider;
        }
    }

    private final JdbcTemplate jdbc;

    Accounts(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * The account for this sign-in: the piper's own if they've signed in before (their email and
     * name brought up to date), otherwise a new one. The first piper ever to sign in on a server
     * takes over account 1, which holds what was there before accounts (V16). An email already
     * signed up through the other service is refused: whether to link the two is undecided
     * (DESIGN.md), so for now they stay apart and the piper is told which to use.
     *
     * @param provider "GOOGLE" or "APPLE"
     * @param subject the service's own id for the piper, which never changes
     */
    @Transactional
    public long signIn(String provider, String subject, String email, String name) {
        Optional<Long> known = idOf(provider, subject);
        if (known.isPresent()) {
            jdbc.update("UPDATE account SET email = ?, name = ? WHERE id = ?", email, name, known.get());
            return known.get();
        }
        if (email != null) {
            Optional<String> other = jdbc.query(
                    "SELECT provider FROM account WHERE lower(email) = lower(?) AND provider <> ?",
                    (row, i) -> row.getString(1), email, provider).stream().findFirst();
            if (other.isPresent()) {
                throw new SignedUpTheOtherWay(other.get());
            }
        }
        int claimed = jdbc.update("UPDATE account SET provider = ?, subject = ?, email = ?, name = ? "
                + "WHERE id = ? AND provider IS NULL", provider, subject, email, name, CurrentAccount.FIRST);
        if (claimed == 1) {
            return CurrentAccount.FIRST;
        }
        return jdbc.queryForObject("INSERT INTO account (provider, subject, email, name) VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, provider, subject, email, name);
    }

    /** The account this sign-in belongs to, if it's been made. */
    public Optional<Long> idOf(String provider, String subject) {
        return jdbc.query("SELECT id FROM account WHERE provider = ? AND subject = ?", (row, i) -> row.getLong(1),
                provider, subject).stream().findFirst();
    }

    public Optional<Account> find(long id) {
        return jdbc.query("SELECT id, provider, email, name FROM account WHERE id = ?",
                (row, i) -> new Account(row.getLong(1), row.getString(2), row.getString(3), row.getString(4)), id)
                .stream().findFirst();
    }
}
