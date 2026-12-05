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

/** "2/4 march" → "2/4 marches", "reel" → "reels"; "piobaireachd" is the same for one or many. */
export function pluralOf(name: string): string {
  if (name === 'piobaireachd') return name
  return name.endsWith('ch') ? `${name}es` : `${name}s`
}

/** A tune type on a chip: "2/4 march", "Strathspey". */
export function typeChip(type: { name: string }): string {
  return capitalised(type.name)
}

/** A tune type heading a group: "2/4 marches", "Strathspeys". */
export function typeHeading(type: { name: string }): string {
  return capitalised(pluralOf(type.name))
}
