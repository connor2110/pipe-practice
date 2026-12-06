package io.github.connor2110.pipepractice.api.account;

import java.util.List;
import org.springframework.security.web.csrf.CsrfToken;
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
     */
    record AccountBody(boolean signInRequired, List<String> providers, boolean signedIn, String provider,
            String email, String name, Long id) {
    }

    private final SignInMode mode;
    private final CurrentAccount current;
    private final Accounts accounts;

    AccountController(SignInMode mode, CurrentAccount current, Accounts accounts) {
        this.mode = mode;
        this.current = current;
        this.accounts = accounts;
    }

    /** Asking sets the CSRF cookie (when sign-in is on), which the app sends back with each change. */
    @GetMapping
    AccountBody get(CsrfToken csrf) {
        if (csrf != null) {
            csrf.getToken();
        }
        if (!mode.required()) {
            return new AccountBody(false, List.of(), true, null, null, null, null);
        }
        return accounts.find(current.id())
                .map(account -> new AccountBody(true, mode.providers(), true, account.provider(), account.email(), account.name(),
                        account.id()))
                .orElseGet(() -> new AccountBody(true, mode.providers(), false, null, null, null, null));
    }
}
