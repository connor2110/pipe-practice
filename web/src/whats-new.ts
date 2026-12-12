/**
 * What's new in Birl (builder note 59; DESIGN.md, "What's new"): one plain sentence for each change
 * a piper would notice, newest first, in the app's voice: what they can now do, not what was built.
 * No version or PR numbers. A PR that changes something a piper would notice adds an entry at the
 * top; one that doesn't, adds none.
 *
 * `id` is the entry's own name, never changed once it's out: it's what a phone remembers seeing.
 */
export interface WhatsNewEntry {
  id: string
  /** The day it reached pipers, as YYYY-MM-DD. */
  date: string
  text: string
}

export const WHATS_NEW: readonly WhatsNewEntry[] = [
  { id: 'send-feedback', date: '2026-12-12',
    text: "Tell Connor what works and what doesn't: Send Feedback is in Settings, on the Account tab." },
  { id: 'capitals', date: '2026-12-12',
    text: 'Titles, settings and buttons now take a capital on each word, and tune types read "2/4 March".' },
  { id: 'gold-accent', date: '2026-12-12',
    text: 'A touch of gold now marks where you are: the page, the tab and your streak.' },
  { id: 'account-rows', date: '2026-12-12',
    text: "Settings' Account tab has one button a row, so nothing's too close to tap." },
  { id: 'dates-from-a-calendar', date: '2026-12-12',
    text: 'Send the assistant a calendar, or tell it a date, and it adds your competitions for you.' },
  { id: 'several-dates', date: '2026-12-12',
    text: 'Add every competition and performance you have coming up, and each gets its fortnight of practice.' },
  { id: 'round-icon', date: '2026-12-12',
    text: 'Installed on a computer, Birl now has a round icon.' },
  { id: 'whats-new', date: '2026-12-12',
    text: "Birl now tells you what's new after an update, and Settings has the full list." },
  { id: 'settings-tabs', date: '2026-12-12',
    text: 'Settings is in three tabs: Practice, Dates and Account.' },
  { id: 'assistant-100', date: '2026-12-11',
    text: 'The assistant now gives you 100 messages a month.' },
  { id: 'jigs-by-time', date: '2026-12-11',
    text: 'Jigs are 6/8, 9/8 or 12/8 now, so a plan can ask for the kind you want.' },
  { id: 'other-device', date: '2026-12-11',
    text: "A change made on another phone or computer first isn't lost: Birl asks you to reload instead." },
  { id: 'archive', date: '2026-12-08',
    text: 'Archive a tune, set or plan instead of deleting it, and bring it back whenever you like.' },
  { id: 'assistant-does-more', date: '2026-12-08',
    text: 'The assistant can make sets and plans, log a night, pause tunes and change your settings for you.' },
  { id: 'share-a-list', date: '2026-12-08',
    text: "You can share a tune list to help improve Birl's list of tune names." },
  { id: 'import', date: '2026-12-06',
    text: 'Add all your tunes at once from a file, through the assistant.' },
]

/**
 * The newest entry this phone has seen. Kept on the phone alone, never on the server; it isn't one
 * piper's practice, so signing out leaves it (phonesCopy).
 */
export const SEEN_KEY = 'birl.whatsNew.seen'

function readSeen(): string | null {
  try {
    return localStorage.getItem(SEEN_KEY)
  } catch {
    return null
  }
}

/** Marks everything up to the newest entry as seen on this phone. */
export function markSeen(entries: readonly WhatsNewEntry[] = WHATS_NEW): void {
  const newest = entries[0]
  if (newest === undefined) return
  try {
    localStorage.setItem(SEEN_KEY, newest.id)
  } catch {
    // Storage off: the block may show again, and OK hides it for this visit.
  }
}

/**
 * The newest entry, if this phone hasn't seen it: what Tonight's "New in Birl" block shows. A
 * phone that has seen nothing yet (a piper's first time on it) is started at the newest, silently,
 * so it sees nothing.
 */
export function unseen(entries: readonly WhatsNewEntry[] = WHATS_NEW): WhatsNewEntry | null {
  const newest = entries[0]
  if (newest === undefined) return null
  const seen = readSeen()
  if (seen === null) {
    markSeen(entries)
    return null
  }
  return seen === newest.id ? null : newest
}

/** Whether the newest entry is new to this phone, without marking anything: for the list's "New". */
export function newestIsNew(entries: readonly WhatsNewEntry[] = WHATS_NEW): boolean {
  const newest = entries[0]
  const seen = readSeen()
  return newest !== undefined && seen !== null && seen !== newest.id
}
