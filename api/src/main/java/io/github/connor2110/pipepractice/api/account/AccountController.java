package io.github.connor2110.pipepractice.api.account;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.settings.SettingsRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Whether the piper is signed in, and as whom: what the app asks first. */
@RestController
@RequestMapping("/account")
class AccountController {

    /**
     * @param signInRequired whether pipers sign in here (false on a developer's machine)
     * @param providers the services to offer ("google", "apple")
     * @param signedIn whether this request is a signed-in piper's
     * @param provider, email, name the account's, when signed in
     * @param id the account's number, when signed in: it never changes, unlike the email, so the app
     *     knows whose practice the phone holds
     * @param admin whether this piper may do an admin's jobs (Admins), so the app shows them
     * @param feedback whether Send Feedback is on here (BIRL_FEEDBACK; builder note 63), so the app
     *     shows it
     */
    record AccountBody(boolean signInRequired, List<String> providers, boolean signedIn, String provider,
            String email, String name, Long id, boolean admin, boolean feedback) {
    }

    private final SignInMode mode;
    private final CurrentAccount current;
    private final Accounts accounts;
    private final AccountData data;
    private final SettingsRepository settings;
    private final Admins admins;
    private final boolean feedback;

    AccountController(SignInMode mode, CurrentAccount current, Accounts accounts, AccountData data,
            SettingsRepository settings, Admins admins,
            @org.springframework.beans.factory.annotation.Value("${BIRL_FEEDBACK:false}") boolean feedback) {
        this.admins = admins;
        this.feedback = feedback;
        this.mode = mode;
        this.current = current;
        this.accounts = accounts;
        this.data = data;
        this.settings = settings;
    }

    /** Asking sets the CSRF cookie (when sign-in is on), which the app sends back with each change. */
    @GetMapping
    AccountBody get(CsrfToken csrf) {
        if (csrf != null) {
            csrf.getToken();
        }
        if (!mode.required()) {
            return new AccountBody(false, List.of(), true, null, null, null, null, admins.isAdmin(), feedback);
        }
        return accounts.find(current.id())
                .map(account -> new AccountBody(true, mode.providers(), true, account.provider(), account.email(), account.name(),
                        account.id(), admins.isAdmin(), feedback))
                .orElseGet(() -> new AccountBody(true, mode.providers(), false, null, null, null, null, false, feedback));
    }

    /** Download my data: everything kept for the piper, as a JSON file named for the day. */
    @GetMapping("/data")
    ResponseEntity<String> download() {
        // The settings in use, even for a piper who never opened Settings (made with the defaults).
        settings.current();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"birl-data-" + LocalDate.now() + ".json\"")
                .body(data.asJson(current.id()));
    }

    /**
     * Delete my account: everything of it, for good, and the sign-in ended. Only with sign-in on:
     * without it there is one shared account, not the piper's to delete.
     */
    @DeleteMapping
    ResponseEntity<Void> delete(HttpServletRequest request) {
        if (!mode.required()) {
            throw new ConflictException("There's no account to delete without sign-in");
        }
        long account = current.id();
        if (account == CurrentAccount.NOBODY) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        data.delete(account);
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        return ResponseEntity.noContent().build();
    }
}
