package io.github.connor2110.pipepractice.api.account;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * Who may use the API (release 3; DESIGN.md, "Sign-in and account"). With sign-in set up
 * (SignInMode), every request but /health and /account needs a signed-in piper: Google's sign-in
 * (OpenID Connect) starts at /oauth2/authorization/google, and coming back makes or finds their
 * account (Accounts). The sign-in is kept in their session, which lives in the database (V17),
 * and SessionAccount finds the account from it. A change
 * needs the CSRF token the app reads from the XSRF-TOKEN cookie. Without sign-in set up, the API is
 * open, as before accounts.
 */
@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain api(HttpSecurity http, SignInMode mode, Accounts accounts, CurrentAccount current) throws Exception {
        if (!mode.required()) {
            http.authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                    .csrf(csrf -> csrf.disable());
            return http.build();
        }
        // The app at "/" reads the token, so the cookie is for the whole site, not just /api.
        CookieCsrfTokenRepository tokens = CookieCsrfTokenRepository.withHttpOnlyFalse();
        tokens.setCookiePath("/");
        http.authorizeHttpRequests(requests -> requests
                        // /actuator is served only on the management port, never the public one
                        // (application.yaml): there, the server's own metrics script reads it.
                        .requestMatchers("/health", "/account", "/error", "/actuator/**").permitAll()
                        .anyRequest().authenticated())
                // The app asks the API, so a request without a session is told so, not redirected.
                .exceptionHandling(errors -> errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .oauth2Login(login -> login
                        .successHandler((request, response, authentication) -> signedIn(request, response, authentication, accounts))
                        .failureHandler((request, response, failure) -> backToTheApp(response, "failed")))
                .logout(logout -> logout
                        .logoutUrl("/sign-out")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(tokens)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .addFilterAfter(new AccountGone(current), AuthorizationFilter.class);
        return http.build();
    }

    /** Back from the service: the piper's account into their session, and on to the app (package-private for tests). */
    static void signedIn(HttpServletRequest request, HttpServletResponse response, Authentication authentication,
            Accounts accounts) throws IOException {
        OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
        OidcUser user = (OidcUser) token.getPrincipal();
        String provider = token.getAuthorizedClientRegistrationId().toUpperCase(Locale.ROOT);
        try {
            // Made or found: from now on SessionAccount finds it from the sign-in.
            accounts.signIn(provider, user.getSubject(), user.getEmail(), user.getFullName());
            response.sendRedirect("/");
        } catch (Accounts.SignedUpTheOtherWay other) {
            SecurityContextHolder.clearContext();
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            backToTheApp(response, other.provider().toLowerCase(Locale.ROOT));
        }
    }

    /** The app's own address, not the API's: it shows what happened ("?sign-in=failed"). */
    private static void backToTheApp(HttpServletResponse response, String outcome) throws IOException {
        response.sendRedirect("/?sign-in=" + outcome);
    }
}
