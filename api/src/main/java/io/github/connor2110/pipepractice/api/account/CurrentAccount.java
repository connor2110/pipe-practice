package io.github.connor2110.pipepractice.api.account;

/**
 * Whose data this request sees (docs/PLAN.md section 9: from release 3 every record belongs to an
 * account). Hibernate scopes every owned entity to it (see {@link AccountScope}): queries see only
 * this account's rows, and new rows are given it.
 */
public interface CurrentAccount {

    /** The account the practice from before accounts belongs to (migration V16). */
    long FIRST = 1;

    /** No one signed in: no account has it, so nothing is seen and nothing can be saved. */
    long NOBODY = 0;

    /** The current account's id. */
    long id();
}
