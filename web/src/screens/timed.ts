import type { Item } from '../api'

/**
 * Timed items, such as a warm-up (with Advanced on): no tunes, and not logged. On the phone each
 * has one "done" flag in tonight's played flags, where an item's tunes would be, so moving through
 * the session treats it like an item of one tune; the log leaves it out.
 */
export function isTimed(item: Item): boolean {
  return item.kind === 'TIMED'
}

/** Nothing played yet: a flag for each tune, or one for a timed item. */
export function blankPlayed(items: Item[]): boolean[][] {
  return items.map((item) => (isTimed(item) ? [false] : item.tunes.map(() => false)))
}

/** The item's place in the log, which leaves timed items out; null for a timed item. */
export function loggedIndex(items: Item[], index: number): number | null {
  if (items[index] === undefined || isTimed(items[index])) return null
  return items.slice(0, index).filter((item) => !isTimed(item)).length
}
