package io.github.connor2110.pipepractice.api.account;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Where RateLimits is applied: two filters, as the sign-in start is answered inside Spring
 * Security, before anything after it runs. One before security, by address, for the sign-in
 * start and the return from Google; one after it, by the piper's account when they're signed in
 * and by address when they're not. /health is never limited.
 */
@Configuration
class RateLimitFilters {

    /** The path asked for, without the app's own context path (none on the server). */
    private static String pathOf(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    /** Spring Security's filters run at -100 (its default): these go either side of them. */
    private static final int BEFORE_SECURITY = -101;
    private static final int AFTER_SECURITY = 0;

    @Bean
    FilterRegistrationBean<OncePerRequestFilter> signInRateLimit(RateLimits limits, SignInMode mode) {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                String path = pathOf(request);
                boolean signingIn = path.startsWith("/oauth2/") || path.startsWith("/login/");
                if (mode.required() && signingIn && !limits.allowAddress(RateLimits.addressOf(request))) {
                    RateLimits.refuse(response);
                    return;
                }
                chain.doFilter(request, response);
            }
        });
        registration.setOrder(BEFORE_SECURITY);
        return registration;
    }

    @Bean
    FilterRegistrationBean<OncePerRequestFilter> requestRateLimit(RateLimits limits, SignInMode mode, CurrentAccount current) {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                if (mode.required() && !"/health".equals(pathOf(request))) {
                    long account = current.id();
                    boolean allowed = account > CurrentAccount.NOBODY ? limits.allowAccount(account)
                            : limits.allowAddress(RateLimits.addressOf(request));
                    if (!allowed) {
                        RateLimits.refuse(response);
                        return;
                    }
                }
                chain.doFilter(request, response);
            }
        });
        registration.setOrder(AFTER_SECURITY);
        return registration;
    }
}
