package io.github.connor2110.pipepractice.loadtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import io.github.connor2110.pipepractice.api.account.Accounts;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

/** The second guard: present on the classpath, the sign-in still stays off unless BIRL_LOADTEST is "yes". */
class LoadTestSignInAutoConfigurationTest {

    private final WebApplicationContextRunner web = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(LoadTestSignInAutoConfiguration.class))
            .withBean(Accounts.class, () -> mock(Accounts.class));

    @Test
    void offWithoutTheSwitch() {
        web.run(context -> assertThat(context).doesNotHaveBean(FilterRegistrationBean.class));
    }

    @Test
    void offForAnythingButYes() {
        for (String value : new String[] {"true", "1", "on", "no", ""}) {
            web.withPropertyValues(LoadTestSignInAutoConfiguration.SWITCH + "=" + value)
                    .run(context -> assertThat(context).as(value).doesNotHaveBean(FilterRegistrationBean.class));
        }
    }

    @Test
    void onWithYes() {
        web.withPropertyValues(LoadTestSignInAutoConfiguration.SWITCH + "=yes").run(context -> {
            assertThat(context).hasSingleBean(FilterRegistrationBean.class);
            FilterRegistrationBean<?> registration = context.getBean(FilterRegistrationBean.class);
            assertThat(registration.getFilter()).isInstanceOf(LoadTestSignIn.class);
            assertThat(registration.getOrder()).isEqualTo(LoadTestSignInAutoConfiguration.ORDER);
        });
    }

    @Test
    void neverOutsideAWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(LoadTestSignInAutoConfiguration.class))
                .withBean(Accounts.class, () -> mock(Accounts.class))
                .withPropertyValues(LoadTestSignInAutoConfiguration.SWITCH + "=yes")
                .run(context -> assertThat(context).doesNotHaveBean(FilterRegistrationBean.class));
    }

    @Test
    void registeredAsAnAutoConfigurationOnly() throws IOException {
        try (InputStream imports = getClass().getResourceAsStream(
                "/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")) {
            assertThat(imports).isNotNull();
            assertThat(new String(imports.readAllBytes(), StandardCharsets.UTF_8).strip())
                    .isEqualTo(LoadTestSignInAutoConfiguration.class.getName());
        }
    }
}
