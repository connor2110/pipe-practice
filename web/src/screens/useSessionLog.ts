import { useRef, useState } from 'react'
import { api, type Item } from '../api'

/** Which tunes of tonight's items are played: one row per item, one flag per tune. */
export type Played = boolean[][]

export interface SessionLog {
  /** Tonight's items, as the piper has them now. */
  items: Item[]
  played: Played
  /** Ticks or unticks one tune, written to the log at once. */
  mark: (item: number, tune: number, played: boolean) => void
  /**
   * Changes tonight's items (an added item, a swapped tune). `played` says what's played in the
   * new items. Once the session is in the log, the log gets the new items too.
   */
  change: (items: Item[], played: Played) => void
  /** Puts the session in the log now (when "Start playing" is pressed). */
  start: () => void
  /** Resolves once everything marked so far has reached the log. */
  saved: () => Promise<void>
  /** Why the last write failed, if it did. */
  error: string | null
  /** Whether tonight's session is in the log yet: once it is, the plan's suggestions are settled. */
  started: boolean
}

/**
 * Logs tonight as the piper goes (docs/PLAN.md, "log as you go"). The session goes into the log
 * when playing starts or the first tune is ticked; each tick after that is written straight away.
 * Writes are queued, so they reach the log in the order they were made.
 */
export function useSessionLog(date: string, planId: number, lengthSeconds: number, initial: Item[]): SessionLog {
  const [items, setItems] = useState<Item[]>(initial)
  const [played, setPlayed] = useState<Played>(() => initial.map((item) => item.tunes.map(() => false)))
  const [error, setError] = useState<string | null>(null)
  const [started, setStarted] = useState(false)
  const sessionId = useRef<Promise<number> | null>(null)
  const queue = useRef<Promise<void>>(Promise.resolve())
  // Whether the session has been asked for: its writes are queued after it, in order.
  const requested = useRef(false)
  // What the log should hold, for writes queued before a render catches up.
  const current = useRef({ items: initial, played: initial.map((item) => item.tunes.map(() => false)) })

  function asLogged(logItems: Item[], flags: Played) {
    return logItems.map((item, i) => ({
      fixedSetId: item.fixedSetId,
      tunes: item.tunes.map((tune, t) => ({ tuneId: tune.id, played: flags[i]?.[t] ?? false })),
    }))
  }

  function inLog(): Promise<number> {
    sessionId.current ??= api.startSession({
      date,
      lengthMinutes: Math.round(lengthSeconds / 60),
      sessionPlanId: planId,
      items: asLogged(current.current.items, current.current.played.map((row) => row.map(() => false))),
    }).then((session) => session.id)
    return sessionId.current
  }

  function write(step: () => Promise<unknown>) {
    queue.current = queue.current
      .then(async () => {
        await step()
        setError(null)
      })
      .catch((failure: unknown) => setError(failure instanceof Error ? failure.message : String(failure)))
  }

  return {
    items,
    played,
    error,
    started,
    start: () => {
      requested.current = true
      setStarted(true)
      write(inLog)
    },
    mark: (item, tune, value) => {
      requested.current = true
      setStarted(true)
      const next = current.current.played.map((row, i) => (i === item ? row.map((flag, t) => (t === tune ? value : flag)) : row))
      current.current = { ...current.current, played: next }
      setPlayed(next)
      write(async () => api.markPlayed(await inLog(), item, tune, value))
    },
    change: (nextItems, nextPlayed) => {
      current.current = { items: nextItems, played: nextPlayed }
      setItems(nextItems)
      setPlayed(nextPlayed)
      if (requested.current) {
        const logged = asLogged(nextItems, nextPlayed)
        write(async () => api.replaceSessionItems(await inLog(), logged))
      }
    },
    saved: () => queue.current,
  }
}
