package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/** Whether pipers sign in, and the public server refusing to start without a way to. */
class SignInModeTest {

    @Test
    void withNoClientThereIsNoSignInUnlessTheServerRequiresIt() {
        StaticListableBeanFactory none = new StaticListableBeanFactory();

        assertThat(new SignInMode(none.getBeanProvider(ClientRegistrationRepository.class), false).required()).isFalse();
        assertThatIllegalStateException()
                .isThrownBy(() -> new SignInMode(none.getBeanProvider(ClientRegistrationRepository.class), true))
                .withMessageContaining("GOOGLE_CLIENT_ID");
    }

    @Test
    void withGooglesClientPipersSignInWithGoogle() {
        StaticListableBeanFactory google = new StaticListableBeanFactory();
        google.addBean("clients", new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId("made-up-client").clientSecret("made-up-secret").build()));

        SignInMode mode = new SignInMode(google.getBeanProvider(ClientRegistrationRepository.class), true);

        assertThat(mode.required()).isTrue();
        assertThat(mode.providers()).containsExactly("google");
    }
}
