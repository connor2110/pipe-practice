package io.github.connor2110.pipepractice.api;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.ForwardedHeaderFilter;

/**
 * The API's public address, from what the web app's nginx (and Caddy) tell it: https, the domain,
 * and the /api it's served under (web/nginx.conf sends X-Forwarded-Proto, Host and
 * X-Forwarded-Prefix). Sign-in builds Google's return address from it, so it must be
 * https://usebirl.co.uk/api/login/oauth2/code/google, the address registered with Google.
 *
 * <p>Spring Boot's own filter (server.forward-headers-strategy: framework) leaves out the prefix:
 * Spring Framework 7 ignores X-Forwarded-Prefix unless asked, and Boot has no setting for it. So
 * Birl registers the filter itself, with the prefix on, first of all the filters.
 */
@Configuration
class ForwardedHeaders {

    @Bean
    FilterRegistrationBean<ForwardedHeaderFilter> forwardedHeaderFilterWithPrefix() {
        // The X-Forwarded-* headers, which nginx sends, rather than the standard Forwarded header.
        ForwardedHeaderFilter filter = new ForwardedHeaderFilter(false);
        filter.setUseForwardedPrefix(true);
        FilterRegistrationBean<ForwardedHeaderFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setDispatcherTypes(DispatcherType.REQUEST, DispatcherType.ASYNC, DispatcherType.ERROR);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
