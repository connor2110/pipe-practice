package io.github.connor2110.pipepractice.api.account;

import java.util.Locale;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * The signed-in piper's account: the one their sign-in (the service and its id for them) belongs
 * to, looked up once per request. With no sign-in set up it's account 1, as before accounts. Not
 * signed in, or outside a request, it's nobody's: nothing is seen.
 */
@Component
class SessionAccount implements CurrentAccount {

    /** The request attribute holding the account's id, once looked up. */
    static final String ATTRIBUTE = "birl.account";

    private final SignInMode mode;
    private final Accounts accounts;

    SessionAccount(SignInMode mode, Accounts accounts) {
        this.mode = mode;
        this.accounts = accounts;
    }

    @Override
    public long id() {
        if (!mode.required()) {
            return FIRST;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof OAuth2AuthenticationToken token) || !(token.getPrincipal() instanceof OidcUser user)) {
            return NOBODY;
        }
        RequestAttributes request = RequestContextHolder.getRequestAttributes();
        if (request != null && request.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST) instanceof Long known) {
            return known;
        }
        String provider = token.getAuthorizedClientRegistrationId().toUpperCase(Locale.ROOT);
        long id = accounts.idOf(provider, user.getSubject()).orElse(NOBODY);
        if (request != null) {
            request.setAttribute(ATTRIBUTE, id, RequestAttributes.SCOPE_REQUEST);
        }
        return id;
    }
}
