import { useRef, useState } from 'react'
import { api, type Item } from '../api'

/** Which tunes of tonight's items are played: one row per item, one flag per tune. */
export type Played = boolean[][]

export interface SessionLog {
  played: Played
  /** Ticks or unticks one tune, written to the log at once. */
  mark: (item: number, tune: number, played: boolean) => void
  /** Puts the session in the log now (when "Start playing" is pressed). */
  start: () => void
  /** Resolves once everything marked so far has reached the log. */
  saved: () => Promise<void>
  /** Why the last write failed, if it did. */
  error: string | null
  /** Whether tonight's session is in the log yet: once it is, tonight's items are settled. */
  started: boolean
}

/**
 * Logs tonight as the piper goes (docs/PLAN.md, "log as you go"). The session goes into the log
 * when playing starts or the first tune is ticked; each tick after that is written straight away.
 * Writes are queued, so they reach the log in the order they were made.
 */
export function useSessionLog(date: string, planId: number, lengthSeconds: number, items: Item[]): SessionLog {
  const [played, setPlayed] = useState<Played>(() => items.map((item) => item.tunes.map(() => false)))
  const [error, setError] = useState<string | null>(null)
  const [started, setStarted] = useState(false)
  const sessionId = useRef<Promise<number> | null>(null)
  const queue = useRef<Promise<void>>(Promise.resolve())

  function inLog(): Promise<number> {
    sessionId.current ??= api.startSession({
      date,
      lengthMinutes: Math.round(lengthSeconds / 60),
      sessionPlanId: planId,
      items: items.map((item) => ({
        fixedSetId: item.fixedSetId,
        tunes: item.tunes.map((tune) => ({ tuneId: tune.id, played: false })),
      })),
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
    played,
    error,
    started,
    start: () => {
      setStarted(true)
      write(inLog)
    },
    mark: (item, tune, value) => {
      setStarted(true)
      setPlayed((now) => now.map((row, i) => (i === item ? row.map((flag, t) => (t === tune ? value : flag)) : row)))
      write(async () => api.markPlayed(await inLog(), item, tune, value))
    },
    saved: () => queue.current,
  }
}
