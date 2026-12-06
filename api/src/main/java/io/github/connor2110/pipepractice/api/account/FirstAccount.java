package io.github.connor2110.pipepractice.api.account;

import org.springframework.stereotype.Component;

/**
 * Until sign-in is built (release 3), every request is the first account's: the one piper there
 * has been so far. Sign-in replaces this with the signed-in piper's account.
 */
@Component
class FirstAccount implements CurrentAccount {

    @Override
    public long id() {
        return FIRST;
    }
}
