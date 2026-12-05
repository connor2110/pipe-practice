import { useEffect, useState } from 'react'
import { api, type Item, type Recommendation } from '../api'
import { longDate, minutesAndSeconds, nightsInARow } from '../format'
import { useLoad } from '../useLoad'
import { Done } from './Done'
import { Playing } from './Playing'
import { SLOT_NAMES } from './slots'
import { Tick } from './Tick'
import { clearInProgress, readInProgress, saveInProgress } from './tonightInProgress'
import { useSessionLog, type Resume, type SessionLog } from './useSessionLog'

/**
 * Tonight: the recommended session as a running order, ticked off as it's played, then the
 * playing screen and the end of the session. `onFocus` hides the tabs while playing and at the end.
 */
export function Tonight({ date, onFocus }: { date: string; onFocus: (focused: boolean) => void }) {
  // A session already under way in this tab (before a reload) carries on, rather than a new one.
  const [resumed] = useState(() => readInProgress(date))
  const tonight = useLoad(() => (resumed ? Promise.resolve(resumed.recommendation) : api.recommend(date)), date)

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
  return <TonightSession date={date} recommendation={tonight.value} onFocus={onFocus}
    resume={resumed ? { sessionId: resumed.sessionId, played: resumed.played, unsent: resumed.unsent ?? [] } : undefined} />
}

type Mode = 'overview' | 'playing' | 'done'

function TonightSession({ date, recommendation, onFocus, resume }: {
  date: string
  recommendation: Recommendation
  onFocus: (focused: boolean) => void
  resume?: Resume
}) {
  const items = recommendation.items
  const log = useSessionLog(date, recommendation.plan.id, recommendation.lengthSeconds, items, resume)
  // Once the session is in the log, this tab remembers it and what's ticked, for a reload.
  useEffect(() => {
    if (log.sessionId !== null) {
      saveInProgress({ date, recommendation, sessionId: log.sessionId, played: log.played, unsent: log.unsent })
    }
  }, [date, recommendation, log.sessionId, log.played, log.unsent])
  const [mode, setMode] = useState<Mode>('overview')
  const [current, setCurrent] = useState(0)

  function show(next: Mode) {
    setMode(next)
    onFocus(next !== 'overview')
  }

  if (mode === 'playing') {
    return <Playing items={items} log={log} current={current} onMove={setCurrent}
      onWhole={() => show('overview')} onDone={() => show('done')} />
  }
  if (mode === 'done') {
    return <Done date={date} items={items} log={log} onBack={() => show('playing')} onFinish={() => {
      clearInProgress()
      show('overview')
    }} />
  }

  const upNext = items.findIndex((_, i) => log.played[i]?.some((played) => !played))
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
      </header>
      <h1 className="title">Tonight</h1>

      <div className="chips">
        <span className="chip">{recommendation.plan.name}</span>
        <span className="chip figures">{minutesAndSeconds(recommendation.lengthSeconds)}</span>
      </div>

      {recommendation.notices.map((notice) => (
        <p key={notice} className="notice">{notice}</p>
      ))}

      <ol className="running-order hairline-list">
        {items.map((item, index) => (
          <ItemBlock key={index} item={item} index={index} log={log} upNext={index === upNext} />
        ))}
      </ol>

      <p className="secondary figures total">
        {minutesAndSeconds(recommendation.totalSeconds)} of {minutesAndSeconds(recommendation.lengthSeconds)} planned
      </p>
      {log.error && <p role="alert">Couldn't save that: {log.error}</p>}
      {items.length > 0 && upNext >= 0 && (
        <button type="button" className="primary-button" onClick={startPlaying}>Start playing</button>
      )}
    </main>
  )
}

function ItemBlock({ item, index, log, upNext }: { item: Item; index: number; log: SessionLog; upNext: boolean }) {
  return (
    <li className="item-block">
      <div className="item-heading">
        <span className="block-label">{item.name}</span>
        {upNext && <span className="tag tag-gold">Up next</span>}
        <span className="secondary figures item-time">{minutesAndSeconds(item.lengthSeconds)}</span>
      </div>
      <ul className="hairline-list">
        {item.tunes.map((tune, t) => {
          const played = log.played[index]?.[t] ?? false
          return (
            <li key={`${tune.id}-${t}`} className={`tune-row${played ? ' played' : ''}`}>
              {item.kind === 'FORMAT' && <span className="slot secondary">{SLOT_NAMES[tune.type]}</span>}
              <span className="tune-name">{tune.name}</span>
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
