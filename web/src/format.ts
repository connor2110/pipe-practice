// How times, dates and counts read in the app.

/** 1:05, 28:50, 75:00: minutes and seconds, minutes running past an hour. */
export function minutesAndSeconds(seconds: number): string {
  const minutes = Math.floor(seconds / 60)
  return `${minutes}:${String(seconds % 60).padStart(2, '0')}`
}

/** "Friday 5 December": how the date reads above "Tonight". */
export function longDate(isoDate: string): string {
  return new Date(`${isoDate}T12:00:00`).toLocaleDateString('en-GB', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  })
}

/** Today's date on the piper's own phone, as the API takes it: 2026-12-05. */
export function today(now: Date = new Date()): string {
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}

/** "2 days ago", "today", "yesterday", or nothing yet. */
export function sinceLastPlayed(lastPlayed: string | null, todayIso: string): string {
  if (lastPlayed === null) {
    return 'not played yet'
  }
  const days = Math.round((Date.parse(todayIso) - Date.parse(lastPlayed)) / 86_400_000)
  if (days <= 0) return 'today'
  if (days === 1) return 'yesterday'
  return `${days} days ago`
}

/** "12 nights in a row", "1 night in a row". */
export function nightsInARow(nights: number): string {
  return `${nights} ${nights === 1 ? 'night' : 'nights'} in a row`
}

/** "strathspey" → "Strathspey": sentence case for a label. */
export function capitalised(words: string): string {
  return words.charAt(0).toUpperCase() + words.slice(1)
}

/** Joining words that stay lower case in a title unless first or last (builder note 62). */
const SMALL_WORDS = new Set(['a', 'an', 'the', 'and', 'or', 'of', 'to', 'in', 'on', 'for', 'by', 'at', 'with'])

/**
 * Title case, Connor's rule (builder note 62; DESIGN.md, "Capitals"): a capital on every word,
 * except the small joining words unless first or last. "2/4 march" → "2/4 March", "usual lengths
 * by type" → "Usual Lengths by Type". A word that already has a capital ("MSR", "Birl", "MSRs")
 * is left as it is, and so is one that starts with a figure ("3/4s") or anything after an
 * apostrophe ("What's").
 */
export function titleCase(words: string): string {
  const parts = words.split(' ')
  return parts.map((word, index) => {
    const lower = word.toLowerCase()
    if (index !== 0 && index !== parts.length - 1 && SMALL_WORDS.has(lower)) return lower
    // "3/4s", "6/8": a word that starts with a figure is left as it is.
    if (/^[0-9]/.test(word)) return word
    const first = word.search(/[a-z]/i)
    if (first === -1 || /[A-Z]/.test(word)) return word
    return word.slice(0, first) + word.charAt(first).toUpperCase() + word.slice(first + 1)
  }).join(' ')
}

/** "2/4 march" → "2/4 marches", "reel" → "reels"; "piobaireachd" is the same for one or many. */
export function pluralOf(name: string): string {
  if (name === 'piobaireachd') return name
  return name.endsWith('ch') ? `${name}es` : `${name}s`
}

/** A tune type on a chip, standing alone: "2/4 March", "Slow Air" (builder note 62). */
export function typeChip(type: { name: string }): string {
  return titleCase(type.name)
}

/**
 * An item's name standing alone (a group heading, a row): a TYPE item's name is the app's own
 * ("3/4 marches" → "3/4 Marches"); a set's or a format's may be the piper's, and a timed block's
 * label is, so those are left as they are (builder note 62). Inside a sentence, use `item.name`.
 */
export function itemName(item: { kind: string; name: string }): string {
  return item.kind === 'TYPE' ? titleCase(item.name) : item.name
}

/** A tune type heading a group: "2/4 Marches", "Strathspeys" (builder note 62). */
export function typeHeading(type: { name: string }): string {
  return titleCase(pluralOf(type.name))
}
