import { useEffect, useRef, useState } from 'react'
import { api, ApiError, friendlyError, newStartKey, startSession, type Item } from '../api'
import { useOnline } from '../useOnline'
import { blankPlayed, isTimed, loggedIndex } from './timed'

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
  /** Null if the session hadn't reached the log yet (started offline, say): it's started again. */
  sessionId: number | null
  played: Played
  /** Ticks that hadn't reached the log yet: sent again straight away. */
  unsent: Tick[]
  /** Whether a change of items hadn't reached the log yet: sent again straight away. */
  itemsUnsent?: boolean
  /** The key the session is started with, so a start repeated after a reload finds it. */
  startKey?: string
  /** Whether the piper had pressed Done (kept by Tonight, not used here). */
  finished?: boolean
}

export interface SessionLog {
  /** Tonight's items, as the piper has them now. */
  items: Item[]
  played: Played
  /** Tonight's session in the log, once it's there. */
  sessionId: number | null
  /** The key tonight's session is started with, kept with it on the phone. */
  startKey: string
  /** Ticks shown on screen that the log doesn't have yet, in the order they were made. */
  unsent: Tick[]
  /** Whether a change of items (a swap, an added item) hasn't reached the log yet. */
  itemsUnsent: boolean
  /** Ticks or unticks one tune, written to the log at once. */
  mark: (item: number, tune: number, played: boolean) => void
  /**
   * Changes tonight's items (an added item, a swapped tune). `played` says what's played in the
   * new items. Once the session is in the log, the log gets the new items too.
   */
  change: (items: Item[], played: Played) => void
  /** Puts the session in the log now (when "Start playing" is pressed). */
  start: () => void
  /** Resolves once every tick and change so far has reached the log; rejects while any hasn't. */
  saved: () => Promise<void>
  /** Why the log is behind the screen, while it is. */
  error: string | null
  /** Whether the writes behind `error` are being tried again (a refusal isn't: it says why). */
  retrying: boolean
  /** Whether anything tonight hasn't reached the log yet: a tick, a change of items, the session. */
  pending: boolean
  /** Whether tonight's session is in the log yet: once it is, the plan's suggestions are settled. */
  started: boolean
}

/** How long before a write that failed is tried again by itself. */
const RETRY_MS = 10_000

/** What the screen says while writes that couldn't reach Birl wait to be tried again. */
export const NOT_SAVED_YET = 'Not saved yet. Trying again.'

/**
 * Logs tonight as the piper goes (docs/PLAN.md, "log as you go"). The session goes into the log
 * when playing starts or the first tune is ticked; each tick after that is written straight away.
 *
 * A tick waits in `unsent` until the log has it. Every write sends whatever is waiting, in the
 * order it was made, so a write that failed goes again with the next one rather than being lost;
 * the error stays until nothing is waiting. Writes run one at a time, in order. If starting the
 * session fails, the next write tries that again too.
 *
 * Ticks name places in tonight's items, so none waits across a change of them. A change of items
 * (a swap, an added item) rewrites the session's items in the log with what's played in each, so
 * it carries every tick made before it, and the ticks waiting then are dropped at once. Until it
 * reaches the log it waits too (`itemsUnsent`), and goes first. Starting the session sends what's
 * played already, so a start after a change carries the ticks made before that change.
 */
export function useSessionLog(date: string, planId: number, lengthSeconds: number, initial: Item[],
  resume?: Resume): SessionLog {
  const startPlayed = resume?.played ?? blankPlayed(initial)
  const [items, setItems] = useState<Item[]>(initial)
  const [played, setPlayed] = useState<Played>(startPlayed)
  const [error, setError] = useState<string | null>(null)
  const [retrying, setRetrying] = useState(false)
  // Each failure counts anew, so the retry below is set again after one that fails too.
  const [failures, setFailures] = useState(0)
  const { online } = useOnline()
  const [loggedId, setLoggedId] = useState<number | null>(resume?.sessionId ?? null)
  const [started, setStarted] = useState(resume !== undefined)
  const sessionId = useRef<number | null>(resume?.sessionId ?? null)
  // One key for tonight's start, however many times it's tried (docs/PLAN.md, release 2).
  const [startKey] = useState(() => resume?.startKey ?? newStartKey())
  const queue = useRef<Promise<void>>(Promise.resolve())
  // What the log should hold, for writes queued before a render catches up.
  const current = useRef({ items: initial, played: startPlayed })
  // Ticks the log doesn't have yet, by "item/tune", with the value to write. A Map keeps the order
  // they were made, and a later tick of the same tune replaces the earlier one.
  const unsent = useRef(new Map<string, Tick>(
    (resume?.unsent ?? []).map((tick) => [`${tick.item}/${tick.tune}`, tick])))
  // The same, for rendering and for the copy kept for a reload.
  const [waiting, setWaiting] = useState<Tick[]>(resume?.unsent ?? [])
  // A change of items the log doesn't have yet.
  const itemsChanged = useRef(resume?.itemsUnsent ?? false)
  const [itemsWaiting, setItemsWaiting] = useState(resume?.itemsUnsent ?? false)
  // Whether the session should be in the log even with nothing ticked ("Start playing").
  const wanted = useRef(resume !== undefined)

  // A timed item (a warm-up) isn't logged: the log has the other items, in order.
  function asLogged(logItems: Item[], flags: Played) {
    return logItems.flatMap((item, i) => (isTimed(item) ? [] : [{
      fixedSetId: item.fixedSetId,
      tunes: item.tunes.map((tune, t) => ({ tuneId: tune.id, played: flags[i]?.[t] ?? false })),
    }]))
  }

  /**
   * After a write that carried the items (and ticks) of `now`: the change of items no longer
   * waits, and with `ticksToo` neither do the ticks.
   */
  function carried(now: { items: Item[]; played: Played }, ticksToo: boolean) {
    if (current.current.items !== now.items) return // Changed again meanwhile: that change still waits.
    itemsChanged.current = false
    setItemsWaiting(false)
    if (ticksToo && current.current === now) {
      // Nothing ticked meanwhile, so every tick waiting was carried. (A tick made meanwhile keeps
      // the ones waiting: re-sending them is harmless, as the places haven't changed.)
      unsent.current.clear()
      setWaiting([])
    }
  }

  async function ensureStarted(): Promise<number> {
    if (sessionId.current === null) {
      const now = current.current
      const session = await startSession({
        date,
        lengthMinutes: Math.round(lengthSeconds / 60),
        sessionPlanId: planId,
        items: asLogged(now.items, now.played),
      }, startKey)
      sessionId.current = session.id
      setLoggedId(session.id)
      // The ticks still go one by one after it; repeating what the start carried is harmless.
      carried(now, false)
    }
    return sessionId.current
  }

  /** Sends what's waiting; stops at the first failure, leaving the rest to wait. */
  async function send(): Promise<void> {
    if (!wanted.current) return
    const id = await ensureStarted()
    if (itemsChanged.current) {
      const now = current.current
      await api.replaceSessionItems(id, asLogged(now.items, now.played))
      carried(now, true)
    }
    for (const [key, tick] of unsent.current) {
      // Ticks name places on screen; the log's places leave timed items out. A change of items
      // clears the ticks waiting, so tonight's items now are the ones they were made against.
      const place = loggedIndex(current.current.items, tick.item)
      if (place !== null) await api.markPlayed(id, place, tick.tune, tick.played)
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
      .then(() => {
        setError(null)
        setRetrying(false)
      })
      .catch((thrown: unknown) => {
        // The API refusing a write (4xx) won't change by trying again: say its sentence. Anything
        // else (no connection, the server down) is tried again by itself.
        const refused = thrown instanceof ApiError && thrown.status >= 400 && thrown.status < 500
        setError(refused ? friendlyError(thrown) : NOT_SAVED_YET)
        setRetrying(!refused)
        setFailures((n) => n + 1)
      })
  }

  // When the connection comes back, whatever is waiting goes (DESIGN.md, "Offline").
  useEffect(() => {
    const retry = () => {
      if (unsent.current.size > 0 || itemsChanged.current || (wanted.current && sessionId.current === null)) flush()
    }
    window.addEventListener('online', retry)
    return () => window.removeEventListener('online', retry)
    // flush only reads refs, so the listener needs setting once.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  // A write that failed while online is tried again on its own, every so often, as the screen
  // says ("Not saved yet. Trying again.": DESIGN.md, "Loading and waiting").
  useEffect(() => {
    if (!retrying || !online) return
    const timer = setTimeout(() => {
      if (unsent.current.size > 0 || itemsChanged.current || (wanted.current && sessionId.current === null)) flush()
    }, RETRY_MS)
    return () => clearTimeout(timer)
    // flush only reads refs.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [failures, retrying, online])

  // Writes carried over from before a reload go to the log straight away.
  useEffect(() => {
    if (unsent.current.size > 0 || itemsChanged.current || (wanted.current && sessionId.current === null)) flush()
    // Once, on mount: later ticks flush as they're made.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  return {
    items,
    played,
    sessionId: loggedId,
    startKey,
    unsent: waiting,
    itemsUnsent: itemsWaiting,
    // Offline isn't an error: the ticks are kept and go when the phone is back (DESIGN.md).
    error: online ? error : null,
    retrying,
    pending: waiting.length > 0 || itemsWaiting || (started && loggedId === null),
    started,
    start: () => {
      setStarted(true)
      wanted.current = true
      flush()
    },
    mark: (item, tune, value) => {
      const next = current.current.played.map((row, i) => (i === item ? row.map((flag, t) => (t === tune ? value : flag)) : row))
      current.current = { ...current.current, played: next }
      setPlayed(next)
      setStarted(true)
      wanted.current = true
      // A timed item's "done" stays on the phone: it starts the session, but isn't logged.
      if (!isTimed(current.current.items[item] ?? { kind: 'TYPE' } as Item)) {
        unsent.current.set(`${item}/${tune}`, { item, tune, played: value })
        setWaiting([...unsent.current.values()])
      }
      flush()
    },
    change: (nextItems, nextPlayed) => {
      current.current = { items: nextItems, played: nextPlayed }
      setItems(nextItems)
      setPlayed(nextPlayed)
      // The ticks waiting name places in the old items; the change carries what they said.
      unsent.current.clear()
      setWaiting([])
      if (wanted.current) {
        itemsChanged.current = true
        setItemsWaiting(true)
        flush()
      }
    },
    saved: () => queue.current.then(() => {
      if (unsent.current.size > 0 || itemsChanged.current || (wanted.current && sessionId.current === null)) {
        throw new Error('Some of tonight isn\'t in the log yet')
      }
    }),
  }
}
