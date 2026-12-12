import { useEffect, useState } from 'react'
import { api, type Item } from '../api'
import { itemName, minutesAndSeconds, titleCase } from '../format'
import { noteFinished } from '../install'
import { keepNextNight } from './keptRecommendation'
import { useLoad } from '../useLoad'
import { secondsPlayed } from './Playing'
import { Sheet } from '../Sheet'
import { ItemTick, Tick } from './Tick'
import type { SessionLog } from './useSessionLog'
import { isTimed } from './timed'

/**
 * "Done for tonight": the streak including tonight, the time played and the tunes played, then
 * what was logged, item by item. Everything is already in the log; tapping an item corrects it
 * straight away.
 */
export function Done({ date, items, log, onBack, onFinish }: {
  date: string
  items: Item[]
  log: SessionLog
  onBack: () => void
  onFinish: () => void
}) {
  // A night finished on this phone counts towards offering the home screen (DESIGN.md).
  useEffect(() => noteFinished(date), [date])
  // The item whose tunes are being corrected, in a sheet.
  const [correcting, setCorrecting] = useState<number | null>(null)
  // Once tonight's ticks have reached the log, the streak and the next plan include tonight. If
  // any didn't, the figures wait rather than show a streak that leaves tonight out. They load
  // again after a correction here, and once a failed write has gone through.
  const progress = useLoad(async () => {
    await log.saved()
    return api.progress(date)
  }, `${date}/${log.played.flat().map(Number).join('')}/${log.error ?? ''}`)
  // Once tonight is in the log, the next night's session is fetched and kept, for opening offline.
  const inLog = progress.state === 'ready'
  useEffect(() => {
    if (inLog) keepNextNight(date)
  }, [inLog, date])
  const planned = items.reduce((sum, item) => sum + item.tunes.length, 0)
  // A timed block's "done" isn't a tune.
  const tunesPlayed = log.played.filter((_, i) => items[i] && !isTimed(items[i])).flat().filter(Boolean).length

  return (
    <main className="screen">
      <h1 className="title">Done for Tonight</h1>
      <div className="streak-figures done-figures">
        <Figure value={progress.state === 'ready' ? String(progress.value.streaks.current) : '…'}
          label="nights in a row" accent />
        <Figure value={minutesAndSeconds(secondsPlayed(items, log.played))} label="played" />
        <Figure value={`${tunesPlayed} of ${planned}`} label="tunes" />
      </div>

      <h2 className="block-label group-heading">What Was Logged</h2>
      <ul className="hairline-list">
        {items.map((item, i) => {
          const flags = log.played[i] ?? []
          const count = flags.filter(Boolean).length
          const state = count === flags.length ? 'played' : count === 0 ? 'skipped' : 'part'
          if (isTimed(item)) {
            // Not in the log, so nothing to correct: just whether it was done.
            return (
              <li key={i} className="logged-row" aria-label={`${item.name}: ${count > 0 ? 'done' : 'skipped'}, not logged`}>
                <ItemTick state={count > 0 ? 'played' : 'skipped'} />
                <span className="logged-text">
                  <span>{item.name}</span>
                  <span className="secondary logged-detail">{minutesAndSeconds(item.lengthSeconds)}, not logged</span>
                </span>
              </li>
            )
          }
          return (
            <li key={i}>
              <button type="button" className="logged-row" onClick={() => setCorrecting(i)}
                aria-label={`${itemName(item)}: ${state === 'part' ? 'part played' : state}. Tap to change`}>
                <ItemTick state={state} />
                <span className="logged-text">
                  <span>{itemName(item)}</span>
                  {state === 'part' && (
                    <span className="secondary logged-detail">
                      Played {item.tunes.filter((_, t) => flags[t]).map((tune) => tune.name).join(', ')}; not{' '}
                      {item.tunes.filter((_, t) => !flags[t]).map((tune) => tune.name).join(', ')}
                    </span>
                  )}
                </span>
              </button>
            </li>
          )
        })}
      </ul>

      {correcting !== null && items[correcting] && (
        <CorrectRow item={items[correcting]} index={correcting} log={log} onClose={() => setCorrecting(null)} />
      )}

      {log.error && (
        <p className={log.retrying ? 'secondary' : undefined} role={log.retrying ? 'status' : 'alert'}>{log.error}</p>
      )}
      {progress.state === 'ready' && progress.value.nextPlan && (
        <p className="secondary">Next time: {progress.value.nextPlan.name}</p>
      )}

      <button type="button" className="primary-button" onClick={onFinish}>Done</button>
      <button type="button" className="link-button back-link" onClick={onBack}>Back to the Session</button>
    </main>
  )
}

function Figure({ value, label, accent = false }: { value: string; label: string; accent?: boolean }) {
  return (
    <div>
      <span className={`big-figure figures${accent ? '' : ' plain'}`}>{value}</span>
      <span className="secondary">{label}</span>
    </div>
  )
}

const COUNT_WORDS = ['', 'one', 'two', 'three', 'four', 'five', 'six', 'seven', 'eight', 'nine', 'ten']

/**
 * Correcting a row (DESIGN.md): a sheet with a tick per tune, plus "All three" and "None of it",
 * saying how the item is logged. Each tick goes to the log straight away, as everywhere else.
 */
function CorrectRow({ item, index, log, onClose }: {
  item: Item
  index: number
  log: SessionLog
  onClose: () => void
}) {
  const flags = log.played[index] ?? []
  const count = flags.filter(Boolean).length
  const markAll = (played: boolean) => item.tunes.forEach((_, t) => {
    if ((flags[t] ?? false) !== played) log.mark(index, t, played)
  })
  const all = item.tunes.length === 1 ? 'Played'
    : item.tunes.length === 2 ? 'Both' : `All ${titleCase(COUNT_WORDS[item.tunes.length] ?? String(item.tunes.length))}`
  const logged = count === flags.length ? 'Logged as played.'
    : count === 0 ? 'Logged as not played.'
    : "Logged as part played: the tunes ticked count as played, the others don't."
  return (
    <Sheet title={itemName(item)} onClose={onClose}>
      <ul className="hairline-list">
        {item.tunes.map((tune, t) => (
          <li key={`${tune.id}-${t}`} className="tune-row">
            <span className="tune-name">{tune.name}</span>
            <span className="tune-figures">
              <Tick played={flags[t] ?? false} label={tune.name} onToggle={() => log.mark(index, t, !(flags[t] ?? false))} />
            </span>
          </li>
        ))}
      </ul>
      <p className="secondary" role="status">{logged}</p>
      <div className="outlined-pair">
        <button type="button" className="chip" onClick={() => markAll(true)}>{all}</button>
        <button type="button" className="chip" onClick={() => markAll(false)}>None of It</button>
      </div>
      <button type="button" className="primary-button" onClick={onClose}>Done</button>
    </Sheet>
  )
}
