package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

/** Who's an admin: the accounts listed, never nobody, and everyone with sign-in off. */
class AdminsTest {

    private static Admins admins(boolean signIn, long account, String listed) {
        SignInMode mode = mock(SignInMode.class);
        when(mode.required()).thenReturn(signIn);
        return new Admins(mode, () -> account, listed);
    }

    @Test
    void theAccountsListedAreAdminsAndNobodyElse() {
        assertThat(admins(true, 1, "1, 7").isAdmin()).isTrue();
        assertThat(admins(true, 7, "1, 7").isAdmin()).isTrue();
        assertThat(admins(true, 2, "1, 7").isAdmin()).isFalse();
        assertThat(admins(true, 1, "").isAdmin()).isFalse();
        assertThat(admins(true, 1, "one, x").isAdmin()).isFalse();
    }

    @Test
    void zeroIsNobodySignedInAndNeverAnAdminEvenIfListed() {
        assertThat(admins(true, CurrentAccount.NOBODY, "0").isAdmin()).isFalse();
    }

    @Test
    void withSignInOffTheOnePiperIsTheAdmin() {
        assertThat(admins(false, CurrentAccount.FIRST, "").isAdmin()).isTrue();
    }
}
