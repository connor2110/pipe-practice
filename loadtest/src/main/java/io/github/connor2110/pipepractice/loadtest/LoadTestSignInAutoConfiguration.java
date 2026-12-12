package io.github.connor2110.pipepractice.loadtest;

import io.github.connor2110.pipepractice.api.account.Accounts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;

/**
 * Adds {@link LoadTestSignIn} to the API, and only when both are true:
 * <ol>
 * <li>this jar is on the classpath, which only the load-test image does (deploy/loadtest/api.Dockerfile,
 *     with Spring Boot's PropertiesLauncher and {@code loader.path}); the API's own image never has it;
 * <li>{@code BIRL_LOADTEST=yes} is set, which only the load test's Compose overlay does. Anything
 *     else, or nothing, and it stays off.
 * </ol>
 * Found through META-INF/spring/...AutoConfiguration.imports, never by the API's component scan,
 * which covers only the api package.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(name = LoadTestSignInAutoConfiguration.SWITCH, havingValue = "yes")
public class LoadTestSignInAutoConfiguration {

    /** The environment variable that must say "yes". */
    static final String SWITCH = "BIRL_LOADTEST";

    /** After Spring Session's filter (so there is a session to keep it in), before Spring Security's (-100). */
    static final int ORDER = -102;

    private static final Logger LOG = LoggerFactory.getLogger(LoadTestSignInAutoConfiguration.class);

    @Bean
    FilterRegistrationBean<LoadTestSignIn> loadTestSignIn(Accounts accounts) {
        LOG.warn("LOAD TEST SIGN-IN IS ON ({}=yes): made-up pipers can sign in at {} without Google. "
                + "Never on a real server.", SWITCH, LoadTestSignIn.PATH);
        FilterRegistrationBean<LoadTestSignIn> registration = new FilterRegistrationBean<>(new LoadTestSignIn(accounts));
        registration.setOrder(ORDER);
        return registration;
    }
}
