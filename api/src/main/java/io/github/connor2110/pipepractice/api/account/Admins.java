package io.github.connor2110.pipepractice.api.account;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Who may do an admin's jobs (PLAN.md: the review of tune names pipers added is an admin's alone
 * from release 3; and reading the tune lists pipers shared). The admins are the accounts named in
 * BIRL_ADMIN_ACCOUNTS (their numbers, comma-separated), set on the server, never in the repo.
 * Unset, nobody is an admin. With sign-in off (a developer's machine) everyone is, as there's
 * only the one piper.
 */
@Component
public class Admins {

    private final SignInMode mode;
    private final CurrentAccount current;
    private final Set<Long> admins;

    Admins(SignInMode mode, CurrentAccount current, @Value("${BIRL_ADMIN_ACCOUNTS:}") String accounts) {
        this.mode = mode;
        this.current = current;
        this.admins = Arrays.stream(accounts.split(","))
                .map(String::strip)
                .filter(id -> id.matches("[0-9]+"))
                .map(Long::valueOf)
                // Never 0: that's nobody signed in (CurrentAccount.NOBODY), never an admin.
                .filter(id -> id > CurrentAccount.NOBODY)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Whether this request is an admin's. */
    public boolean isAdmin() {
        return !mode.required() || admins.contains(current.id());
    }

    /** Refuses anyone else: a 403. */
    public void require() {
        if (!isAdmin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only Birl's admin can do that");
        }
    }
}
