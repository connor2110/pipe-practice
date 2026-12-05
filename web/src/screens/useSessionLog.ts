import { useRef, useState } from 'react'
import { api, type Item } from '../api'

/** Which tunes of tonight's items are played: one row per item, one flag per tune. */
export type Played = boolean[][]

/** A session already in the log, to carry on with (after a reload). */
export interface Resume {
  sessionId: number
  played: Played
}

export interface SessionLog {
  played: Played
  /** Tonight's session in the log, once it's there. */
  sessionId: number | null
  /** Ticks or unticks one tune, written to the log at once. */
  mark: (item: number, tune: number, played: boolean) => void
  /** Puts the session in the log now (when "Start playing" is pressed). */
  start: () => void
  /** Resolves once everything marked so far has reached the log; rejects if any of it didn't. */
  saved: () => Promise<void>
  /** Why the last write failed, if it did. */
  error: string | null
}

/**
 * Logs tonight as the piper goes (docs/PLAN.md, "log as you go"). The session goes into the log
 * when playing starts or the first tune is ticked; each tick after that is written straight away.
 * Writes are queued, so they reach the log in the order they were made. If starting the session
 * fails, the next write tries again rather than failing for good.
 */
export function useSessionLog(date: string, planId: number, lengthSeconds: number, items: Item[],
  resume?: Resume): SessionLog {
  const [played, setPlayed] = useState<Played>(() => resume?.played ?? items.map((item) => item.tunes.map(() => false)))
  const [error, setError] = useState<string | null>(null)
  const [loggedId, setLoggedId] = useState<number | null>(resume?.sessionId ?? null)
  const sessionId = useRef<Promise<number> | null>(resume ? Promise.resolve(resume.sessionId) : null)
  const queue = useRef<Promise<void>>(Promise.resolve())
  // The last write's failure, so saved() can say tonight isn't all in the log.
  const failure = useRef<string | null>(null)

  function started(): Promise<number> {
    if (sessionId.current === null) {
      const starting = api.startSession({
        date,
        lengthMinutes: Math.round(lengthSeconds / 60),
        sessionPlanId: planId,
        items: items.map((item) => ({
          fixedSetId: item.fixedSetId,
          tunes: item.tunes.map((tune) => ({ tuneId: tune.id, played: false })),
        })),
      }).then((session) => {
        setLoggedId(session.id)
        return session.id
      })
      sessionId.current = starting
      // A failed start isn't kept: the next write asks again.
      starting.catch(() => {
        if (sessionId.current === starting) sessionId.current = null
      })
    }
    return sessionId.current
  }

  function write(step: () => Promise<unknown>) {
    queue.current = queue.current
      .then(async () => {
        await step()
        failure.current = null
        setError(null)
      })
      .catch((thrown: unknown) => {
        failure.current = thrown instanceof Error ? thrown.message : String(thrown)
        setError(failure.current)
      })
  }

  return {
    played,
    sessionId: loggedId,
    error,
    start: () => write(started),
    mark: (item, tune, value) => {
      setPlayed((now) => now.map((row, i) => (i === item ? row.map((flag, t) => (t === tune ? value : flag)) : row)))
      write(async () => api.markPlayed(await started(), item, tune, value))
    },
    saved: () => queue.current.then(() => {
      if (failure.current !== null) throw new Error(failure.current)
    }),
  }
}
