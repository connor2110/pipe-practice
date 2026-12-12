package io.github.connor2110.pipepractice.loadtest;

import io.github.connor2110.pipepractice.api.account.Accounts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.IdTokenClaimNames;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * The load test's way in: {@code POST /loadtest/sign-in?subject=loadtest-7} signs that made-up
 * piper in, ending exactly where a real Google sign-in does (SecurityConfig.signedIn): their account
 * made or found by {@link Accounts#signIn}, and a Google OpenID sign-in for that subject kept in a new
 * session, in the database. Everything after that is the real path: the session cookie, the CSRF
 * cookie from GET /account, SessionAccount and the per-piper rate limit.
 *
 * <p>Only subjects named {@code loadtest-} and a number are taken, so it can never sign in as a real
 * piper (Google's subjects are numbers alone). Any other path goes straight on.
 */
final class LoadTestSignIn extends OncePerRequestFilter {

    static final String PATH = "/loadtest/sign-in";

    private static final Pattern SUBJECT = Pattern.compile("loadtest-([0-9]{1,6})");

    private final Accounts accounts;

    LoadTestSignIn(Accounts accounts) {
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!PATH.equals(path)) {
            chain.doFilter(request, response);
            return;
        }
        if (!"POST".equals(request.getMethod())) {
            response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
            return;
        }
        String subject = request.getParameter("subject");
        Matcher made = subject == null ? null : SUBJECT.matcher(subject);
        if (made == null || !made.matches()) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Only load-test pipers: loadtest-<number>");
            return;
        }
        String email = subject + "@loadtest.invalid";
        String name = "Load-test piper " + made.group(1);
        accounts.signIn("GOOGLE", subject, email, name);

        // A new session, as after a real sign-in, holding the sign-in as Spring Security keeps it.
        HttpSession old = request.getSession(false);
        if (old != null) {
            old.invalidate();
        }
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(googleSignIn(subject, email, name));
        request.getSession(true).setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
    }

    /** What Google's sign-in leaves: an OpenID user for the subject, from the "google" registration. */
    static OAuth2AuthenticationToken googleSignIn(String subject, String email, String name) {
        Instant now = Instant.now();
        OidcIdToken token = new OidcIdToken("made-up-load-test-token", now, now.plus(Duration.ofHours(1)),
                Map.<String, Object>of(IdTokenClaimNames.SUB, subject, StandardClaimNames.EMAIL, email,
                        StandardClaimNames.NAME, name));
        List<GrantedAuthority> authorities = List.of(new OidcUserAuthority(token));
        return new OAuth2AuthenticationToken(new DefaultOidcUser(authorities, token), authorities, "google");
    }
}
