package io.github.connor2110.pipepractice.api.account;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;

/**
 * Whether pipers sign in here. On the server, Google's (and later Apple's) client details come
 * from the environment (deploy/.env.example) and sign-in is required. Without them, as on a
 * developer's machine and in the tests, there is no sign-in: everything is account 1's, as before
 * accounts.
 */
@Component
public class SignInMode {

    /** The services pipers can sign in with, as Spring names them. */
    static final List<String> PROVIDERS = List.of("google", "apple");

    private final List<String> available;

    SignInMode(ObjectProvider<ClientRegistrationRepository> clients) {
        List<String> found = new ArrayList<>();
        ClientRegistrationRepository repository = clients.getIfAvailable();
        if (repository != null) {
            for (String provider : PROVIDERS) {
                ClientRegistration registration = repository.findByRegistrationId(provider);
                if (registration != null) {
                    found.add(provider);
                }
            }
        }
        this.available = List.copyOf(found);
    }

    public boolean required() {
        return !available.isEmpty();
    }

    /** The services set up here, such as ["google"]. */
    public List<String> providers() {
        return available;
    }
}
