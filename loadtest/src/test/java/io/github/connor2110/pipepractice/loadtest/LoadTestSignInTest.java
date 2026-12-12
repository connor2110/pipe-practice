package io.github.connor2110.pipepractice.loadtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.connor2110.pipepractice.api.account.Accounts;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

class LoadTestSignInTest {

    private final Accounts accounts = mock(Accounts.class);
    private final LoadTestSignIn filter = new LoadTestSignIn(accounts);
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    private static MockHttpServletRequest signIn(String subject) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", LoadTestSignIn.PATH);
        if (subject != null) {
            request.setParameter("subject", subject);
        }
        return request;
    }

    @Test
    void signsInAsGoogleWouldInANewSession() throws Exception {
        MockHttpServletRequest request = signIn("loadtest-7");
        MockHttpSession before = new MockHttpSession();
        request.setSession(before);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(chain.getRequest()).as("answered here, never passed on").isNull();
        verify(accounts).signIn("GOOGLE", "loadtest-7", "loadtest-7@loadtest.invalid", "Load-test piper 7");
        assertThat(before.isInvalid()).isTrue();
        SecurityContext context = (SecurityContext) request.getSession(false)
                .getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) context.getAuthentication();
        assertThat(token.getAuthorizedClientRegistrationId()).isEqualTo("google");
        assertThat(token.isAuthenticated()).isTrue();
        assertThat(((OidcUser) token.getPrincipal()).getSubject()).isEqualTo("loadtest-7");
    }

    @Test
    void behindNginxUnderApi() throws Exception {
        MockHttpServletRequest request = signIn("loadtest-1");
        request.setContextPath("/api");
        request.setRequestURI("/api" + LoadTestSignIn.PATH);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(204);
    }

    @Test
    void neverARealPipersSubject() throws Exception {
        for (String subject : new String[] {"104857392018475629384", "loadtest-", "loadtest-1x", "LOADTEST-1", "x-loadtest-1", ""}) {
            MockHttpServletResponse refused = new MockHttpServletResponse();
            filter.doFilter(signIn(subject), refused, new MockFilterChain());
            assertThat(refused.getStatus()).as(subject).isEqualTo(400);
        }
        filter.doFilter(signIn(null), response, chain);
        assertThat(response.getStatus()).isEqualTo(400);
        verifyNoInteractions(accounts);
    }

    @Test
    void onlyAPost() throws Exception {
        MockHttpServletRequest request = signIn("loadtest-1");
        request.setMethod("GET");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(405);
        verifyNoInteractions(accounts);
    }

    @Test
    void everythingElseGoesStraightOn() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/sessions/recommend");
        request.setParameter("subject", "loadtest-1");

        filter.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isSameAs(request);
        assertThat(request.getSession(false)).isNull();
        verifyNoInteractions(accounts);
    }
}
