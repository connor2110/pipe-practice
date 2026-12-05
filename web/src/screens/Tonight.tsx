import { useState, type ReactNode } from 'react'
import { api, type Item, type LoggedSession, type Progress, type Recommendation, type Tune } from '../api'
import { AddItem } from './AddItem'
import { longDate, minutesAndSeconds, nightsInARow } from '../format'
import { useLoad } from '../useLoad'
import { DateComing, itemsNotIn, LongerNight, ShorterNight } from './Choices'
import { Done } from './Done'
import { Playing } from './Playing'
import { SLOT_NAMES } from './slots'
import { Swap } from './Swap'
import { swapTune } from './swapTune'
import { Tick } from './Tick'
import { useSessionLog, type SessionLog } from './useSessionLog'

const LENGTHS = [20, 30, 45, 60]

/**
 * Tonight: the recommended session as a running order, ticked off as it's played, then the
 * playing screen and the end of the session. `onFocus` hides the tabs while playing and at the end.
 */
export function Tonight({ date, onFocus }: { date: string; onFocus: (focused: boolean) => void }) {
  // Tonight's length: the usual one unless the piper picks another.
  const [minutes, setMinutes] = useState<number | undefined>(undefined)
  // After a session tonight, the piper can still play another.
  const [another, setAnother] = useState(false)
  const key = `${date}/${minutes ?? 'usual'}`
  const tonight = useLoad(() => api.recommend(date, minutes), key)
  // What else Tonight shows if it can: tonight's sessions so far, and progress. Not essential.
  const extras = useLoad(() => Promise.all([
    api.sessionsOn(date).catch(() => []),
    api.progress(date).catch(() => null),
    api.tunes().catch(() => []),
  ]), date)

  if (tonight.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (tonight.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title">Tonight</h1>
        <p role="alert">{tonight.message}</p>
      </main>
    )
  }
  const [sessions, progress, tunes] = extras.state === 'ready' ? extras.value : [[], null, []]
  const playedTonight = sessions.filter((session) => session.items.some((item) => item.tunes.some((tune) => tune.played)))
  if (playedTonight.length > 0 && !another) {
    return <AlreadyPlayed date={date} sessions={playedTonight} tunes={tunes} nextPlan={progress?.nextPlan?.name ?? null}
      onAnother={() => setAnother(true)} />
  }
  return <Answers key={key} date={date} recommendation={tonight.value} onMinutes={setMinutes} onFocus={onFocus}
    context={{ progress, lastPlayed: lastPlayed(progress) }} />
}

/** What Tonight knows besides the recommendation: for "Last played", and why a tune repeats. */
interface Context {
  progress: Progress | null
  lastPlayed: string | null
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
      <h1 className="title">Done for tonight</h1>
      <p className="figures">
        {played.length} {played.length === 1 ? 'tune' : 'tunes'} played{seconds > 0 && `, ${minutesAndSeconds(seconds)}`}.
      </p>
      {nextPlan && <p className="secondary">Next time: {nextPlan}</p>}
      <button type="button" className="chip wide-chip" onClick={onAnother}>Play another session</button>
    </main>
  )
}

/**
 * The piper's answers to tonight's suggestions: fewer or more items for the length, extra items
 * before a date. Nothing changes until they answer, and once the session is in the log the items
 * are settled and the suggestions go.
 */
function Answers({ date, recommendation, onMinutes, onFocus, context }: {
  date: string
  recommendation: Recommendation
  onMinutes: (minutes: number | undefined) => void
  onFocus: (focused: boolean) => void
  context: Context
}) {
  const [items, setItems] = useState<Item[]>(recommendation.items)
  const [lengthAnswered, setLengthAnswered] = useState(false)
  const [dateAnswered, setDateAnswered] = useState(false)
  // "Drop something else": the items the piper chose to drop, while choosing.
  const [chosen, setChosen] = useState<Set<number> | null>(null)
  const suggestion = recommendation.suggestion
  const shorter = suggestion !== null && suggestion.totalSeconds < recommendation.totalSeconds
  const suggested = shorter ? itemsNotIn(recommendation.items, suggestion.items) : new Set<number>()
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
          onDrop={() => {
            setItems(chosen === null ? suggestion.items : recommendation.items.filter((_, i) => !chosen.has(i)))
            setLengthAnswered(true)
          }}
          onKeep={() => setLengthAnswered(true)}
          onChoose={() => setChosen(new Set(suggested))} />
      )}
      {lengthPending && !shorter && (
        <LongerNight recommendation={recommendation}
          onAdd={() => {
            setItems(suggestion.items)
            setLengthAnswered(true)
          }}
          onDecline={() => setLengthAnswered(true)} />
      )}
      {!dateAnswered && recommendation.dateReport && (
        <DateComing recommendation={recommendation}
          onAdd={() => {
            setItems([...items, ...(recommendation.dateReport?.offeredAdditions ?? [])])
            setDateAnswered(true)
          }}
          onDecline={() => setDateAnswered(true)} />
      )}
    </>
  )
  // The session is keyed on its items: an answer that changes them starts it afresh (it can only
  // come before anything is logged).
  return (
    <TonightSession key={items.map((item) => item.tunes.map((tune) => tune.id).join('.')).join('|')}
      date={date} recommendation={recommendation} items={items} dropped={dropped} choices={choices}
      primaryTaken={lengthPending} onMinutes={onMinutes} onFocus={onFocus} context={context}
      onToggleDrop={lengthPending && shorter && chosen !== null ? toggleDrop : undefined} />
  )
}

type Mode = 'overview' | 'playing' | 'swap' | 'done'

function TonightSession({ date, recommendation, items: planned, dropped, choices, primaryTaken, onMinutes, onFocus, context,
  onToggleDrop }: {
  date: string
  recommendation: Recommendation
  items: Item[]
  dropped: Set<number>
  choices: ReactNode
  primaryTaken: boolean
  onMinutes: (minutes: number | undefined) => void
  onFocus: (focused: boolean) => void
  context: Context
  /** While the piper chooses what to drop: toggles an item. */
  onToggleDrop?: (index: number) => void
}) {
  const log = useSessionLog(date, recommendation.plan.id, recommendation.lengthSeconds, planned)
  const items = log.items
  const [mode, setMode] = useState<Mode>('overview')
  const [current, setCurrent] = useState(0)
  const [choosingLength, setChoosingLength] = useState(false)
  const [adding, setAdding] = useState(false)

  function show(next: Mode) {
    setMode(next)
    onFocus(next !== 'overview')
  }

  if (mode === 'playing') {
    return <Playing items={items} log={log} current={current} onMove={setCurrent}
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
  if (mode === 'done') {
    return <Done date={date} items={items} log={log} onBack={() => show('playing')} onFinish={() => show('overview')} />
  }

  const upNext = items.findIndex((_, i) => log.played[i]?.some((played) => !played))
  // After two or more days without playing, the streak line says when the piper last played.
  const daysSince = context.lastPlayed === null ? 0 : Math.round((Date.parse(date) - Date.parse(context.lastPlayed)) / 86_400_000)
  const gap = recommendation.streaks.current === 0 && daysSince >= 2 ? daysSince : null
  const total = items.reduce((sum, item) => sum + item.lengthSeconds, 0)
  function startPlaying() {
    log.start()
    setCurrent(Math.max(0, upNext))
    show('playing')
  }

  return (
    <main className="screen">
      <header className="tonight-header">
        <span className="secondary">{longDate(date)}</span>
        {recommendation.streaks.current > 0 && (
          <span className="streak">{nightsInARow(recommendation.streaks.current)}</span>
        )}
        {gap !== null && <span className="secondary">Last played {gap} days ago</span>}
      </header>
      <h1 className="title">Tonight</h1>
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
        <button type="button" className="chip" aria-expanded={adding} onClick={() => setAdding(!adding)}>Add item</button>
      </div>
      {adding && (
        <AddItem date={date} items={items} onCancel={() => setAdding(false)} onAdd={(item) => {
          log.change([...items, item], [...log.played, item.tunes.map(() => false)])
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
        {items.map((item, index) => (
          <ItemBlock key={index} item={item} index={index} log={log} upNext={index === upNext && !dropped.has(index)}
            dropped={dropped.has(index)} repeats={repeatNotes(items, index, context.progress)}
            onToggleDrop={onToggleDrop && (() => onToggleDrop(index))} />
        ))}
      </ol>

      <p className="secondary figures total">
        {minutesAndSeconds(total)} of {minutesAndSeconds(recommendation.lengthSeconds)} planned
      </p>
      {log.error && <p role="alert">Couldn't save that: {log.error}</p>}
      {items.length > 0 && upNext >= 0 && (
        <button type="button" className={primaryTaken ? 'chip wide-chip' : 'primary-button'} onClick={startPlaying}>
          Start playing
        </button>
      )}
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

function ItemBlock({ item, index, log, upNext, dropped, repeats, onToggleDrop }: {
  item: Item
  index: number
  log: SessionLog
  upNext: boolean
  dropped: boolean
  repeats: (string | null)[]
  onToggleDrop?: () => void
}) {
  return (
    <li className={`item-block${dropped ? ' dropped' : ''}`}>
      <div className="item-heading">
        <span className="block-label">{item.name}</span>
        {upNext && <span className="tag tag-gold">Up next</span>}
        {dropped && <span className="visually-hidden">(suggested for dropping)</span>}
        <span className="secondary figures item-time">{minutesAndSeconds(item.lengthSeconds)}</span>
        {onToggleDrop && (
          <button type="button" className="chip" aria-pressed={dropped} onClick={onToggleDrop}
            aria-label={`${dropped ? 'Keep' : 'Drop'} ${item.name}`}>{dropped ? 'Keep' : 'Drop'}</button>
        )}
      </div>
      <ul className="hairline-list">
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
                <Tick played={played} label={tune.name} onToggle={() => log.mark(index, t, !played)} />
              </span>
            </li>
          )
        })}
      </ul>
    </li>
  )
}
