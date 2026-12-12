/**
 * What Birl keeps on the phone (its "birl." keys in local storage): tonight's session, nights not
 * yet sent, the kept recommendation, and the like. It's one piper's: when they sign out, or another
 * piper signs in on the same phone, it goes, so nothing of one piper's is ever sent to another's
 * account (DESIGN.md, "Sign-in and account").
 */

/** Whose the phone's copy is: the number of the account it was kept under ("42"). */
const OWNER = 'birl.owner'

/** Kept on sign-out: the phone's, not a piper's (what's new it has seen, builder note 59). */
const THE_PHONES = new Set(['birl.whatsNew.seen'])

/** Forgets everything Birl keeps on the phone, and that it was signed in. */
export function forgetThePhonesCopy(): void {
  try {
    Object.keys(localStorage).filter((key) => key.startsWith('birl.') && !THE_PHONES.has(key))
      .forEach((key) => localStorage.removeItem(key))
    localStorage.setItem('birl.signIn', 'signed-out')
  } catch {
    // Storage off: nothing was kept.
  }
}

/**
 * The phone's copy belongs to this account from now on (its number, which never changes: an email
 * can change, or be missing for two pipers alike). If it was kept under another piper, it's
 * forgotten first: it can't go to their account from here, and must never go to this one. A copy
 * from before sign-in (no owner) is this piper's: their practice moves into their account.
 */
export function ownedBy(owner: string): void {
  try {
    const before = localStorage.getItem(OWNER)
    if (before !== null && before !== owner) forgetThePhonesCopy()
    localStorage.setItem(OWNER, owner)
  } catch {
    // Storage off: nothing was kept.
  }
}
