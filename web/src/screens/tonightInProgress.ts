import type { Recommendation } from '../api'
import type { Played, Tick } from './useSessionLog'

/**
 * Tonight's session while it's being played: what was recommended, its session in the log, what's
 * ticked, and which ticks hadn't reached the log yet (sent again after a reload). Kept in this
 * browser tab, so a reload carries on with the same session rather than logging a second one (the
 * log itself stays the record of what was played). Storage can be missing or refused, so every
 * use is guarded and the app works without it.
 */
export interface InProgress {
  date: string
  recommendation: Recommendation
  sessionId: number
  played: Played
  unsent: Tick[]
  /** Whether a change of items (a swap, an added item) hadn't reached the log yet. */
  itemsUnsent?: boolean
}

const KEY = 'birl.tonight'

/** Tonight's session in progress, if there is one for this date. */
export function readInProgress(date: string): InProgress | null {
  try {
    const raw = sessionStorage.getItem(KEY)
    if (raw === null) return null
    const saved = JSON.parse(raw) as InProgress
    return saved.date === date ? saved : null
  } catch {
    return null
  }
}

export function saveInProgress(session: InProgress): void {
  try {
    sessionStorage.setItem(KEY, JSON.stringify(session))
  } catch {
    // Without storage, a reload starts afresh; the log still has everything played.
  }
}

export function clearInProgress(): void {
  try {
    sessionStorage.removeItem(KEY)
  } catch {
    // Nothing to clear.
  }
}
