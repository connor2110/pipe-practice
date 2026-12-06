package io.github.connor2110.pipepractice.api.account;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * The services pipers sign in with, from the server's environment (deploy/.env.example). Only
 * those given are set up; with none, there's no sign-in (SignInMode). Google's client is made in
 * Google Cloud by Connor, with https://birlpractice.com/api/login/oauth2/code/google as its return
 * address. Apple's comes next.
 */
@Configuration
class SignInClients {

    @Bean
    @ConditionalOnExpression("!'${GOOGLE_CLIENT_ID:}'.isBlank()")
    ClientRegistrationRepository clientRegistrations(@Value("${GOOGLE_CLIENT_ID}") String clientId,
            @Value("${GOOGLE_CLIENT_SECRET}") String clientSecret) {
        return new InMemoryClientRegistrationRepository(CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(clientId)
                .clientSecret(clientSecret)
                .build());
    }
}
