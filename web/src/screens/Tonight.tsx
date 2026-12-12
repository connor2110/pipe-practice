import { ArrowLeftRight } from 'lucide-react'
import { useEffect, useState, type ReactNode } from 'react'
import { api, type Item, type ItemTune, type LoggedSession, type Progress, type Recommendation, type Tune, type TonightAsk } from '../api'
import { AddItem } from './AddItem'
import { itemName, longDate, minutesAndSeconds, nightsInARow } from '../format'
import { useLoad } from '../useLoad'
import { DateComing, extrasNotIn, itemsNotIn, LongerNight, ShorterNight } from './Choices'
import { Done } from './Done'
import { Playing } from './Playing'
import { SLOT_NAMES } from './slots'
import { Swap } from './Swap'
import { swapTune } from './swapTune'
import { Tick } from './Tick'
import { keepNextNight, recommendTonight, usedUpTo } from './keptRecommendation'
import { blankPlayed, isTimed } from './timed'
import { clearInProgress, leftovers, readInProgress, saveInProgress, sendLeftovers } from './tonightInProgress'
import { InstalledBlocks } from './Installed'
import { NotSaved, OfflineNote } from './Offline'
import { useSessionLog, type Resume, type SessionLog } from './useSessionLog'
import { Failed, Loader } from '../Waiting'

const LENGTHS = [20, 30, 45, 60]

/**
 * Tonight: the recommended session as a running order, ticked off as it's played, then the
 * playing screen and the end of the session. `onFocus` hides the tabs while playing and at the end.
 */
export function Tonight({ date, onFocus, asked }: {
  date: string
  onFocus: (focused: boolean) => void
  /** A length and plan the piper asked the assistant for (builder note 33); else the usual and the next. */
  asked?: TonightAsk | null
}) {
  // Tonight's length: the usual one unless the piper picks another.
  const [minutes, setMinutes] = useState<number | undefined>(asked?.minutes ?? undefined)
  const planId = asked?.planId ?? undefined
  // After a session tonight, the piper can still play another.
  const [another, setAnother] = useState(false)
  const key = `${date}/${minutes ?? 'usual'}/${planId ?? 'next'}`
  // A session already under way on this phone (before a reload, or the app closed) carries on,
  // rather than a new one.
  const [resumed] = useState(() => readInProgress(date))
  // Sessions from earlier nights that the phone couldn't save (it was offline): sent as soon as
  // they can be, and warned about if they have waited days (DESIGN.md, "Offline").
  const [left, setLeft] = useState(() => leftovers(date))
  const anyLeft = left.length > 0
  useEffect(() => {
    if (!anyLeft) return
    const send = () => {
      void sendLeftovers(date).then(setLeft)
    }
    send()
    window.addEventListener('online', send)
    return () => window.removeEventListener('online', send)
  }, [date, anyLeft])
  const tonight = useLoad(() => (resumed ? Promise.resolve(resumed.recommendation) : recommendTonight(date, minutes, planId)), key)
  // What else Tonight shows if it can: tonight's sessions so far, and progress. Not essential.
  const extras = useLoad(() => Promise.all([
    api.sessionsOn(date).catch(() => []),
    api.progress(date).catch(() => null),
    api.tunes().catch(() => []),
  ]), date)

  // Both, before choosing between tonight's session and "Done for tonight": choosing early could
  // swap a session the piper had just started for "Done for tonight" when the sessions arrived.
  // The extras never fail (each falls back to nothing), so this waits only for them to answer.
  if (tonight.state === 'loading' || extras.state === 'loading') {
    // Working out tonight: the loader, where the session will appear (DESIGN.md).
    return <main className="screen" aria-busy="true"><h1 className="title main-title">Tonight</h1><Loader /></main>
  }
  if (tonight.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title main-title">Tonight</h1>
        <Failed message={tonight.message} retry={tonight.retry} />
      </main>
    )
  }
  const [sessions, progress, tunes] = extras.state === 'ready' ? extras.value : [[], null, []]
  const playedTonight = sessions.filter((session) => session.items.some((item) => item.tunes.some((tune) => tune.played)))
  // "Done for tonight" only when no session is under way in this tab: a resumed one carries on.
  if (playedTonight.length > 0 && !another && !resumed) {
    return <AlreadyPlayed date={date} sessions={playedTonight} tunes={tunes} nextPlan={progress?.nextPlan?.name ?? null}
      onAnother={() => setAnother(true)} />
  }
  return <Answers key={key} date={date} recommendation={tonight.value} onMinutes={setMinutes} onFocus={onFocus}
    context={{ progress, lastPlayed: lastPlayed(progress), leftUnsavedSince: left[0]?.unsavedSince ?? null, anyLeft }}
    resume={resumed ? { sessionId: resumed.sessionId, played: resumed.played, unsent: resumed.unsent ?? [],
      itemsUnsent: resumed.itemsUnsent ?? false, startKey: resumed.startKey, finished: resumed.finished } : undefined} />
}

/** What Tonight knows besides the recommendation: for "Last played", and why a tune repeats. */
interface Context {
  progress: Progress | null
  lastPlayed: string | null
  /** Whether an earlier night's session is still only on this phone, waiting to be sent. */
  anyLeft: boolean
  /** Since when the oldest of those has been unsaved. */
  leftUnsavedSince: string | null
}

/** The last date anything was played, from progress. */
function lastPlayed(progress: Progress | null): string | null {
  const dates = (progress?.tunes ?? []).map((tune) => tune.lastPlayed).filter((d): d is string => d !== null)
  return dates.length === 0 ? null : dates.reduce((a, b) => (a > b ? a : b))
}

/** "Done for tonight", after a session: the tunes and time played, the next plan, and another session. */
function AlreadyPlayed({ date, sessions, tunes, nextPlan, onAnother }: {
  date: string
  sessions: LoggedSession[]
  tunes: Tune[]
  nextPlan: string | null
  onAnother: () => void
}) {
  const lengths = new Map(tunes.map((tune) => [tune.id, tune.lengthSeconds]))
  const played = sessions.flatMap((session) => session.items.flatMap((item) => item.tunes.filter((tune) => tune.played)))
  const seconds = played.reduce((sum, tune) => sum + (lengths.get(tune.tuneId) ?? 0), 0)
  return (
    <main className="screen">
      <header className="tonight-header"><span className="secondary">{longDate(date)}</span></header>
      <h1 className="title main-title">Done for Tonight</h1>
      <p className="figures">
        {played.length} {played.length === 1 ? 'tune' : 'tunes'} played{seconds > 0 && `, ${minutesAndSeconds(seconds)}`}.
      </p>
      {nextPlan && <p className="secondary">Next time: {nextPlan}</p>}
      <button type="button" className="chip wide-chip" onClick={onAnother}>Play Another Session</button>
    </main>
  )
}

/**
 * The piper's answers to tonight's suggestions: fewer or more items for the length, extra items
 * before a date. Nothing changes until they answer, and once the session is in the log the items
 * are settled and the suggestions go.
 */
function Answers({ date, recommendation, onMinutes, onFocus, context, resume }: {
  date: string
  recommendation: Recommendation
  onMinutes: (minutes: number | undefined) => void
  onFocus: (focused: boolean) => void
  context: Context
  resume?: Resume
}) {
  // The two answers are kept apart and tonight's items worked out from both, so answering one
  // never undoes the other: the length answer picks the items, the date answer adds its extras.
  const [lengthTaken, setLengthTaken] = useState<boolean | null>(null)
  const [dateTaken, setDateTaken] = useState<boolean | null>(null)
  // "Drop something else": the items the piper chose to drop, while choosing (and once taken).
  const [chosen, setChosen] = useState<Set<number> | null>(null)
  // Items added before the session starts: kept here, beside the answers, so that answering a
  // suggestion afterwards keeps them. (Once it starts, the session log keeps tonight's items.)
  const [added, setAdded] = useState<Item[]>([])
  // Tunes swapped before the session starts, in order, for the same reason: each by the item it
  // was made in (where that item came from, not its place tonight), so an answer that drops,
  // adds or reorders items leaves it with its own item, or leaves it out if that item has gone.
  const [swaps, setSwaps] = useState<Swapped[]>([])
  const suggestion = recommendation.suggestion
  const shorter = suggestion !== null && suggestion.totalSeconds < recommendation.totalSeconds
  const lengthAnswered = lengthTaken !== null
  const dateAnswered = dateTaken !== null
  const suggested = shorter ? itemsNotIn(recommendation.items, suggestion.items) : new Set<number>()
  // Each item with where it came from: the plan's (by its place in the plan), one added, or a
  // date's extra. The suggestion's items are matched to the plan's as the drops are, by name,
  // first to last; one only the suggestion has is its own.
  const planKeyed = recommendation.items.map((item, i) => ({ item, key: `plan:${i}` }))
  const lengthKeyed = chosen !== null ? planKeyed.filter((_, i) => !chosen.has(i))
    : matchedToPlan(recommendation.items, suggestion?.items ?? [])
  const plannedKeyed = lengthTaken && suggestion ? lengthKeyed : planKeyed
  const baseKeyed = [...plannedKeyed, ...added.map((item, i) => ({ item, key: `added:${i}` }))]
  const base = baseKeyed.map((keyed) => keyed.item)
  // The date's report for the night the piper chose: the plan as planned once the length
  // suggestion is declined, so the tunes only the declined items held are offered.
  const report = lengthTaken === false ? recommendation.dateReportAsPlanned : recommendation.dateReport
  const extras = dateTaken ? extrasNotIn(base, report?.offeredAdditions ?? []) : []
  const keyed = [...baseKeyed, ...extras.map((item, i) => ({ item, key: `extra:${i}:${item.name}` }))]
  const items = withSwaps(keyed, swaps)
  const keys = keyed.map((k) => k.key)
  const dropped = !shorter || lengthAnswered ? new Set<number>() : chosen ?? suggested
  const lengthPending = suggestion !== null && !lengthAnswered
  const toggleDrop = (index: number) => {
    const next = new Set(chosen ?? suggested)
    if (next.has(index)) next.delete(index)
    else next.add(index)
    setChosen(next)
  }

  const choices = (
    <>
      {lengthPending && shorter && (
        <ShorterNight recommendation={recommendation} dropped={dropped} choosing={chosen !== null}
          onDrop={() => setLengthTaken(true)}
          onKeep={() => {
            setChosen(null)
            setLengthTaken(false)
          }}
          onChoose={() => setChosen(new Set(suggested))} />
      )}
      {lengthPending && !shorter && (
        <LongerNight recommendation={recommendation}
          onAdd={() => setLengthTaken(true)}
          onDecline={() => setLengthTaken(false)} />
      )}
      {!dateAnswered && report && (
        <DateComing recommendation={{ ...recommendation, dateReport: report }} items={base}
          onAdd={() => setDateTaken(true)}
          onDecline={() => setDateTaken(false)} />
      )}
    </>
  )
  // The session is keyed on its items: an answer that changes them starts it afresh (it can only
  // come before anything is logged).
  return (
    <TonightSession key={items.map((item) => item.tunes.map((tune) => tune.id).join('.')).join('|')}
      date={date} recommendation={recommendation} items={items} keys={keys} dropped={dropped} choices={choices}
      primaryTaken={lengthPending} onMinutes={onMinutes} onFocus={onFocus} context={context} resume={resume}
      onAddBeforeStart={(item) => setAdded([...added, item])}
      onSwapBeforeStart={(swapped) => setSwaps([...swaps, swapped])}
      onToggleDrop={lengthPending && shorter && chosen !== null ? toggleDrop : undefined} />
  )
}

type Mode = 'overview' | 'playing' | 'swap' | 'done'

/**
 * A swap made before the session starts: the item it was made in (where that item came from:
 * "plan:2", "added:0", "extra:1:..."), the tune swapped out (its place and id), and the one in its
 * place.
 */
interface Swapped {
  key: string
  tune: number
  out: number
  picked: ItemTune
}

interface Keyed {
  item: Item
  key: string
}

/**
 * The suggestion's items, each matched to the plan's item of the same name, first to last (as
 * the drops are worked out), so it keeps the plan item's key; one with no match is its own.
 */
function matchedToPlan(plan: Item[], others: Item[]): Keyed[] {
  const used = new Set<number>()
  return others.map((item, j) => {
    const i = plan.findIndex((p, index) => !used.has(index) && p.name === item.name)
    if (i < 0) return { item, key: `suggestion:${j}` }
    used.add(i)
    return { item, key: `plan:${i}` }
  })
}

/**
 * Tonight's items with the swaps made before the start applied, in order. Each goes to the item
 * it was made in, wherever that item now is, and to the tune it swapped out there; one whose item
 * has gone (dropped), or no longer has that tune, is left out.
 */
function withSwaps(keyed: Keyed[], swaps: Swapped[]): Item[] {
  const keys = keyed.map((k) => k.key)
  return swaps.reduce((current, swap) => {
    const i = keys.indexOf(swap.key)
    const tunes = current[i]?.tunes ?? []
    const t = tunes[swap.tune]?.id === swap.out ? swap.tune : tunes.findIndex((tune) => tune.id === swap.out)
    return i < 0 || t < 0 ? current : swapTune(current, blankPlayed(current), i, t, swap.picked).items
  }, keyed.map((k) => k.item))
}

function TonightSession({ date, recommendation, items: planned, keys, dropped, choices, primaryTaken, onMinutes, onFocus, context,
  resume, onAddBeforeStart, onSwapBeforeStart, onToggleDrop }: {
  date: string
  recommendation: Recommendation
  items: Item[]
  /** Where each of the items came from, for a swap made before the start (see Swapped). */
  keys: string[]
  dropped: Set<number>
  choices: ReactNode
  primaryTaken: boolean
  onMinutes: (minutes: number | undefined) => void
  onFocus: (focused: boolean) => void
  context: Context
  resume?: Resume
  /** An item added before the session starts, for the answers to keep. */
  onAddBeforeStart: (item: Item) => void
  /** A tune swapped before the session starts, for the answers to keep. */
  onSwapBeforeStart: (swapped: Swapped) => void
  /** While the piper chooses what to drop: toggles an item. */
  onToggleDrop?: (index: number) => void
}) {
  const log = useSessionLog(date, recommendation.plan.id, recommendation.lengthSeconds, planned, resume)
  // Tonight's items as they are now: the plan's, then any swap or added item.
  const items = log.items
  // Once tonight is started, the phone keeps it and what's ticked, until the log has it all: for a
  // reload, the app closed, or no connection. It keeps tonight's items as answered, and no
  // suggestions: once the session is started they're settled. It notes when something was first
  // left unsaved, for "Not saved for 3 days".
  // Once the piper has pressed Done, the copy goes as soon as the log has everything (at once, if
  // it already does), so a reload shows "Done for tonight" rather than the session again.
  const [finished, setFinished] = useState(resume?.finished ?? false)
  const settled = finished && !log.pending
  useEffect(() => {
    if (settled) {
      clearInProgress()
    } else if (log.started) {
      const since = readInProgress(date)?.unsavedSince ?? null
      saveInProgress({
        date,
        recommendation: { ...recommendation, items, suggestion: null, dateReport: null, dateReportAsPlanned: null },
        sessionId: log.sessionId,
        startKey: log.startKey,
        played: log.played,
        unsent: log.unsent,
        itemsUnsent: log.itemsUnsent,
        unsavedSince: log.pending ? since ?? new Date().toISOString() : null,
        finished,
      })
    }
  }, [date, recommendation, items, log.started, log.sessionId, log.startKey, log.played, log.unsent, log.itemsUnsent,
    log.pending, finished, settled])
  // For opening offline later: once tonight is started, what the phone kept for it is played; once
  // it's in the log, the server can say what the next night's is.
  useEffect(() => {
    if (log.started) usedUpTo(date)
  }, [log.started, date])
  const inLog = log.sessionId !== null
  useEffect(() => {
    if (inLog) keepNextNight(date)
  }, [inLog, date])
  const [mode, setMode] = useState<Mode>('overview')
  const [current, setCurrent] = useState(0)
  const [choosingLength, setChoosingLength] = useState(false)
  const [adding, setAdding] = useState(false)
  // A tune the piper is swapping from the overview, before or during the session.
  const [swapping, setSwapping] = useState<{ item: number; tune: number } | null>(null)

  function show(next: Mode) {
    setMode(next)
    onFocus(next !== 'overview')
  }

  if (mode === 'playing') {
    return <Playing items={items} log={log} current={current} restSeconds={recommendation.restSeconds ?? 0} onMove={setCurrent}
      onWhole={() => show('overview')} onDone={() => show('done')} onSwap={() => setMode('swap')} />
  }
  const playingItem = items[current]
  if (mode === 'swap' && playingItem !== undefined) {
    return <Swap date={date} item={playingItem} items={items} onCancel={() => setMode('playing')}
      onPick={(tune, picked) => {
        const swapped = swapTune(items, log.played, current, tune, picked)
        log.change(swapped.items, swapped.played)
        setMode('playing')
      }} />
  }
  const swappingItem = swapping === null ? undefined : items[swapping.item]
  if (swapping !== null && swappingItem !== undefined) {
    return <Swap date={date} item={swappingItem} items={items} tune={swapping.tune} onCancel={() => setSwapping(null)}
      onPick={(tune, picked) => {
        const out = swappingItem.tunes[tune]
        if (log.started || out === undefined) {
          const swapped = swapTune(items, log.played, swapping.item, tune, picked)
          log.change(swapped.items, swapped.played)
        } else {
          // Kept with the answers, as an added item is, so answering a suggestion keeps it.
          // Before the start, tonight's items are still the answers' ones, in the same order.
          onSwapBeforeStart({ key: keys[swapping.item] ?? '', tune, out: out.id, picked })
        }
        setSwapping(null)
      }} />
  }
  if (mode === 'done') {
    return <Done date={date} items={items} log={log} onBack={() => show('playing')} onFinish={() => {
      // The phone's copy goes only once the log has everything (above): offline, it's what
      // outlasts the app being closed, and is sent from it later.
      setFinished(true)
      show('overview')
    }} />
  }

  const upNext = items.findIndex((_, i) => log.played[i]?.some((played) => !played))
  // After two or more days without playing, the streak line says when the piper last played.
  const daysSince = context.lastPlayed === null ? 0 : Math.round((Date.parse(date) - Date.parse(context.lastPlayed)) / 86_400_000)
  const gap = recommendation.streaks.current === 0 && daysSince >= 2 ? daysSince : null
  // A rest between every two items (Settings), counted in the total, never logged.
  const rest = recommendation.restSeconds ?? 0
  const total = items.reduce((sum, item) => sum + item.lengthSeconds, 0) + rest * Math.max(0, items.length - 1)
  function startPlaying() {
    log.start()
    setCurrent(Math.max(0, upNext))
    show('playing')
  }

  return (
    <main className="screen tonight">
      <header className="tonight-header">
        <span className="secondary">{longDate(date)}</span>
        {recommendation.streaks.current > 0 && (
          <span className="streak streak-dot">{nightsInARow(recommendation.streaks.current)}</span>
        )}
        {gap !== null && <span className="secondary">Last played {gap} days ago</span>}
      </header>
      <h1 className="title main-title">Tonight</h1>
      {/* At the top of the overview, never mid-session (DESIGN.md, "Installed on a phone"). */}
      {!log.started && <OfflineNote pending={context.anyLeft} />}
      {!log.started && <NotSaved since={context.leftUnsavedSince} />}
      {!log.started && <InstalledBlocks />}
      {gap !== null && !log.started && context.lastPlayed && (
        <section className="choice" aria-label="Welcome back">
          <p className="tune-name">Welcome back.</p>
          <p>
            You last played on {longDate(context.lastPlayed)}. There's nothing to catch up on: tonight is the
            next plan in the rotation, as usual.
          </p>
        </section>
      )}

      <div className="chips">
        <span className="chip">{recommendation.plan.name}</span>
        <button type="button" className="chip figures" aria-expanded={choosingLength} disabled={log.started}
          onClick={() => setChoosingLength(!choosingLength)}>
          {minutesAndSeconds(recommendation.lengthSeconds)}
        </button>
        <button type="button" className="chip" aria-expanded={adding} onClick={() => setAdding(!adding)}>Add Item</button>
      </div>
      {adding && (
        <AddItem date={date} items={items} onCancel={() => setAdding(false)} onAdd={(item) => {
          if (log.started) {
            log.change([...items, item], [...log.played, ...blankPlayed([item])])
          } else {
            onAddBeforeStart(item)
          }
          setAdding(false)
        }} />
      )}
      {choosingLength && !log.started && (
        <div className="chips" role="group" aria-label="Tonight's length">
          {LENGTHS.map((length) => (
            <button key={length} type="button" className="chip" aria-pressed={length * 60 === recommendation.lengthSeconds}
              onClick={() => onMinutes(length)}>{length} min</button>
          ))}
          <button type="button" className="chip" onClick={() => onMinutes(undefined)}>Usual</button>
        </div>
      )}

      {!log.started && choices}

      {recommendation.notices.map((notice) => (
        <p key={notice} className="notice">{notice}</p>
      ))}

      <ol className="running-order hairline-list">
        {/* Only the plan's items can be dropped: an added item or a date's extra the piper chose. */}
        {items.map((item, index) => (
          <ItemBlock key={index} item={item} index={index} log={log} upNext={index === upNext && !dropped.has(index)}
            restBefore={index > 0 ? rest : 0}
            dropped={dropped.has(index)} repeats={repeatNotes(items, index, context.progress)}
            onToggleDrop={onToggleDrop && index < recommendation.items.length ? () => onToggleDrop(index) : undefined}
            onSwap={dropped.has(index) ? undefined : (tune) => setSwapping({ item: index, tune })} />
        ))}
      </ol>

      {/* On a wide screen these, with the streak, make a column on the right (DESIGN.md). */}
      <div className="tonight-actions">
        <p className="secondary figures total">
          {minutesAndSeconds(total)} of {minutesAndSeconds(recommendation.lengthSeconds)} planned
        </p>
        {log.error && (
        <p className={log.retrying ? 'secondary' : undefined} role={log.retrying ? 'status' : 'alert'}>{log.error}</p>
      )}
        {items.length > 0 && upNext >= 0 && (
          <button type="button" className={primaryTaken ? 'chip wide-chip' : 'primary-button'} onClick={startPlaying}>
            Start Playing
          </button>
        )}
      </div>
    </main>
  )
}

/**
 * For each tune of an item, why it's there again if it's already earlier in tonight's session:
 * the type ran out ("Again: only 2 reels in rotation"). Fixed sets play their own tunes.
 */
function repeatNotes(items: Item[], index: number, progress: Progress | null): (string | null)[] {
  const item = items[index]
  if (item === undefined || item.kind === 'FIXED_SET') return []
  const seen: number[] = items.slice(0, index).filter((it) => it.kind !== 'FIXED_SET').flatMap((it) => it.tunes.map((t) => t.id))
  return item.tunes.map((tune) => {
    const again = seen.includes(tune.id)
    seen.push(tune.id)
    if (!again) return null
    const inRotation = progress?.tunes.filter((t) => t.type === tune.type && t.inRotation).length
    return inRotation ? `Again: only ${inRotation} of this type in rotation` : 'Again: not enough of this type in rotation'
  })
}

function ItemBlock({ item, index, log, upNext, dropped, repeats, onToggleDrop, restBefore, onSwap }: {
  item: Item
  index: number
  /** The rest before this item, as a thin line above it; 0 for none. */
  restBefore: number
  log: SessionLog
  upNext: boolean
  dropped: boolean
  repeats: (string | null)[]
  onToggleDrop?: () => void
  /**
   * Swaps one of the item's tunes for tonight (DESIGN.md): not in a fixed set, nor once played,
   * nor in an item suggested for dropping.
   */
  onSwap?: (tune: number) => void
}) {
  return (
    <li className={`item-block${dropped ? ' dropped' : ''}`}>
      {restBefore > 0 && <p className="rest-line secondary figures">Rest {minutesAndSeconds(restBefore)}</p>}
      <div className="item-heading">
        <span className="block-label type-heading">{itemName(item)}</span>
        {upNext && <span className="tag tag-gold">Up Next</span>}
        {dropped && <span className="visually-hidden">(suggested for dropping)</span>}
        <span className="secondary figures item-time">{minutesAndSeconds(item.lengthSeconds)}</span>
        {onToggleDrop && (
          <button type="button" className="chip" aria-pressed={dropped} onClick={onToggleDrop}
            aria-label={`${dropped ? 'Keep' : 'Drop'} ${itemName(item)}`}>{dropped ? 'Keep' : 'Drop'}</button>
        )}
      </div>
      <ul className="hairline-list">
        {isTimed(item) && (() => {
          // A warm-up or the like: one tick for "done", kept on the phone, not logged.
          const done = log.played[index]?.[0] ?? false
          return (
            <li className={`tune-row${done ? ' played' : ''}`}>
              <span className="block-text">
                <span className="secondary block-detail">A timed block: it counts towards tonight's time, not the log.</span>
              </span>
              <span className="tune-figures">
                <Tick played={done} label={item.name} onToggle={() => log.mark(index, 0, !done)} />
              </span>
            </li>
          )
        })()}
        {item.tunes.map((tune, t) => {
          const played = log.played[index]?.[t] ?? false
          return (
            <li key={`${tune.id}-${t}`} className={`tune-row${played ? ' played' : ''}`}>
              {item.kind === 'FORMAT' && <span className="slot secondary">{SLOT_NAMES[tune.type]}</span>}
              <span className="block-text">
                <span className="tune-name">{tune.name}</span>
                {repeats[t] && <span className="secondary block-detail">{repeats[t]}</span>}
              </span>
              <span className="tune-figures">
                {onSwap && !played && item.kind !== 'FIXED_SET' && (
                  <button type="button" className="swap-button" aria-label={`Swap ${tune.name}`} onClick={() => onSwap(t)}>
                    <ArrowLeftRight size={20} aria-hidden="true" />
                  </button>
                )}
                <Tick played={played} label={tune.name} onToggle={() => log.mark(index, t, !played)} />
              </span>
            </li>
          )
        })}
      </ul>
    </li>
  )
}
