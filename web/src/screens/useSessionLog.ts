import { useEffect, useRef, useState } from 'react'
import { api, type Item } from '../api'

/** Which tunes of tonight's items are played: one row per item, one flag per tune. */
export type Played = boolean[][]

/** A tick: one tune of one item, played or not. */
export interface Tick {
  item: number
  tune: number
  played: boolean
}

/** A session already in the log, to carry on with (after a reload). */
export interface Resume {
  sessionId: number
  played: Played
  /** Ticks that hadn't reached the log yet: sent again straight away. */
  unsent: Tick[]
}

export interface SessionLog {
  played: Played
  /** Tonight's session in the log, once it's there. */
  sessionId: number | null
  /** Ticks shown on screen that the log doesn't have yet, in the order they were made. */
  unsent: Tick[]
  /** Ticks or unticks one tune, written to the log at once. */
  mark: (item: number, tune: number, played: boolean) => void
  /** Puts the session in the log now (when "Start playing" is pressed). */
  start: () => void
  /** Resolves once every tick so far has reached the log; rejects while any hasn't. */
  saved: () => Promise<void>
  /** Why the log is behind the screen, while it is. */
  error: string | null
  /** Whether tonight's session is in the log yet: once it is, tonight's items are settled. */
  started: boolean
}

/**
 * Logs tonight as the piper goes (docs/PLAN.md, "log as you go"). The session goes into the log
 * when playing starts or the first tune is ticked; each tick after that is written straight away.
 *
 * A tick waits in `unsent` until the log has it. Every write sends whatever is waiting, in the
 * order it was ticked, so a tick whose write failed goes again with the next one rather than
 * being lost; the error stays until nothing is waiting. Writes run one at a time, in order. If
 * starting the session fails, the next write tries that again too.
 */
export function useSessionLog(date: string, planId: number, lengthSeconds: number, items: Item[],
  resume?: Resume): SessionLog {
  const [played, setPlayed] = useState<Played>(() => resume?.played ?? items.map((item) => item.tunes.map(() => false)))
  const [error, setError] = useState<string | null>(null)
  const [loggedId, setLoggedId] = useState<number | null>(resume?.sessionId ?? null)
  const [started, setStarted] = useState(resume !== undefined)
  const sessionId = useRef<number | null>(resume?.sessionId ?? null)
  const queue = useRef<Promise<void>>(Promise.resolve())
  // Ticks the log doesn't have yet, by "item/tune", with the value to write. A Map keeps the order
  // they were made, and a later tick of the same tune replaces the earlier one.
  const unsent = useRef(new Map<string, Tick>(
    (resume?.unsent ?? []).map((tick) => [`${tick.item}/${tick.tune}`, tick])))
  // The same, for rendering and for the copy kept for a reload.
  const [waiting, setWaiting] = useState<Tick[]>(resume?.unsent ?? [])
  // Whether the session should be in the log even with nothing ticked ("Start playing").
  const wanted = useRef(resume !== undefined)

  async function ensureStarted(): Promise<number> {
    if (sessionId.current === null) {
      const session = await api.startSession({
        date,
        lengthMinutes: Math.round(lengthSeconds / 60),
        sessionPlanId: planId,
        items: items.map((item) => ({
          fixedSetId: item.fixedSetId,
          tunes: item.tunes.map((tune) => ({ tuneId: tune.id, played: false })),
        })),
      })
      sessionId.current = session.id
      setLoggedId(session.id)
    }
    return sessionId.current
  }

  /** Sends what's waiting; stops at the first failure, leaving the rest to wait. */
  async function send(): Promise<void> {
    if (!wanted.current) return
    const id = await ensureStarted()
    for (const [key, tick] of unsent.current) {
      await api.markPlayed(id, tick.item, tick.tune, tick.played)
      // Only if the tune wasn't ticked again while this write was on its way.
      if (unsent.current.get(key) === tick) {
        unsent.current.delete(key)
        setWaiting([...unsent.current.values()])
      }
    }
  }

  function flush() {
    queue.current = queue.current
      .then(send)
      .then(() => setError(null))
      .catch((thrown: unknown) => setError(thrown instanceof Error ? thrown.message : String(thrown)))
  }

  // Ticks carried over from before a reload go to the log straight away.
  useEffect(() => {
    if (unsent.current.size > 0) flush()
    // Once, on mount: later ticks flush as they're made.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  return {
    played,
    sessionId: loggedId,
    unsent: waiting,
    error,
    started,
    start: () => {
      setStarted(true)
      wanted.current = true
      flush()
    },
    mark: (item, tune, value) => {
      setPlayed((now) => now.map((row, i) => (i === item ? row.map((flag, t) => (t === tune ? value : flag)) : row)))
      setStarted(true)
      wanted.current = true
      unsent.current.set(`${item}/${tune}`, { item, tune, played: value })
      setWaiting([...unsent.current.values()])
      flush()
    },
    saved: () => queue.current.then(() => {
      if (unsent.current.size > 0 || (wanted.current && sessionId.current === null)) {
        throw new Error('Some of tonight isn\'t in the log yet')
      }
    }),
  }
}
