import { api, newStartKey, startSession, type Recommendation } from '../api'
import { isTimed } from './timed'
import type { Played, Tick } from './useSessionLog'

/**
 * Tonight's session while it's being played, kept on the phone (DESIGN.md, "Offline"): what was
 * recommended, its session in the log (if it has reached the log yet), what's ticked, and what
 * hasn't been saved yet. A reload or reopening the app carries on with the same session rather
 * than logging a second one, and nothing ticked offline is lost when the app is closed. The log
 * itself stays the record of what was played. Storage can be missing or refused, so every use is
 * guarded and the app works without it.
 */
export interface InProgress {
  date: string
  recommendation: Recommendation
  /** Null until the session has reached the log (it was started offline, say). */
  sessionId: number | null
  /** The key the session is started with, so a repeated start can't log it twice. */
  startKey?: string
  played: Played
  unsent: Tick[]
  /** Whether a change of items (a swap, an added item) hadn't reached the log yet. */
  itemsUnsent?: boolean
  /** When something was first left unsaved (ISO date and time); null when it's all saved. */
  unsavedSince?: string | null
  /** Whether the piper had pressed Done: once the log has everything, the copy goes. */
  finished?: boolean
}

const KEY = 'birl.tonight'

function readStored(): InProgress | null {
  try {
    const raw = localStorage.getItem(KEY)
    return raw === null ? null : JSON.parse(raw) as InProgress
  } catch {
    return null
  }
}

/** Tonight's session in progress, if there is one for this date. */
export function readInProgress(date: string): InProgress | null {
  const stored = readStored()
  return stored !== null && stored.date === date ? stored : null
}

export function saveInProgress(session: InProgress): void {
  try {
    localStorage.setItem(KEY, JSON.stringify(session))
  } catch {
    // Without storage, a reload starts afresh; the log still has everything that was saved.
  }
}

export function clearInProgress(): void {
  try {
    localStorage.removeItem(KEY)
  } catch {
    // Nothing to clear.
  }
}

/** Whether a kept session still has something the log doesn't. */
export function unsaved(session: InProgress): boolean {
  return session.sessionId === null || session.unsent.length > 0 || session.itemsUnsent === true
}

const LEFT_KEY = 'birl.unsent'

function readLeft(): InProgress[] {
  try {
    const raw = localStorage.getItem(LEFT_KEY)
    return raw === null ? [] : JSON.parse(raw) as InProgress[]
  } catch {
    return []
  }
}

function saveLeft(left: InProgress[]): void {
  try {
    if (left.length === 0) localStorage.removeItem(LEFT_KEY)
    else localStorage.setItem(LEFT_KEY, JSON.stringify(left))
  } catch {
    // Without storage there was nothing kept to send.
  }
}

/**
 * Sessions from earlier nights that still have something unsaved, oldest first. A session kept
 * from an earlier night moves to this list, so tonight's can't overwrite it; one with nothing
 * unsaved is just forgotten.
 */
export function leftovers(today: string): InProgress[] {
  const stored = readStored()
  const left = readLeft()
  if (stored !== null && stored.date !== today) {
    clearInProgress()
    if (unsaved(stored)) {
      left.push(stored)
      saveLeft(left)
    }
  }
  return left
}

/**
 * Sends the sessions left from earlier nights (the app was closed offline): each whole, as the
 * phone has it, in one write that carries every tick. Each one sent is forgotten; the rest wait
 * for the next try. Resolves to what is still left.
 */
export function sendLeftovers(today: string): Promise<InProgress[]> {
  // One send at a time: a second (the app opening just as the connection returns) waits for the
  // first rather than logging the same night again. The phone's copy is shared by every tab and
  // the installed app, so across them a lock does the same: each reads the list only once it
  // holds it, by when another's sends are off the list.
  const locks = typeof navigator === 'undefined' ? undefined : navigator.locks
  sending ??= (locks === undefined ? sendEach(today) : locks.request(LEFT_KEY, () => sendEach(today))).finally(() => {
    sending = null
  })
  return sending
}

let sending: Promise<InProgress[]> | null = null

async function sendEach(today: string): Promise<InProgress[]> {
  const still: InProgress[] = []
  for (const session of leftovers(today)) {
    // A timed item (a warm-up) isn't logged.
    const items = session.recommendation.items.flatMap((item, i) => (isTimed(item) ? [] : [{
      fixedSetId: item.fixedSetId,
      tunes: item.tunes.map((tune, t) => ({ tuneId: tune.id, played: session.played[i]?.[t] ?? false })),
    }]))
    try {
      if (session.sessionId === null) {
        await startSession({
          date: session.date,
          lengthMinutes: Math.round(session.recommendation.lengthSeconds / 60),
          sessionPlanId: session.recommendation.plan.id,
          items,
        }, session.startKey ?? newStartKey())
      } else {
        await api.replaceSessionItems(session.sessionId, items)
      }
    } catch {
      still.push(session)
    }
  }
  saveLeft(still)
  return still
}
