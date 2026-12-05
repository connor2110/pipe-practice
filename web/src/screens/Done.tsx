import { api, type Item } from '../api'
import { minutesAndSeconds } from '../format'
import { useLoad } from '../useLoad'
import { secondsPlayed } from './Playing'
import { ItemTick } from './Tick'
import type { SessionLog } from './useSessionLog'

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
  // Once tonight's ticks have reached the log, the streak and the next plan include tonight. If
  // any didn't, the figures wait rather than show a streak that leaves tonight out. They load
  // again after a correction here, and once a failed write has gone through.
  const progress = useLoad(async () => {
    await log.saved()
    return api.progress(date)
  }, `${date}/${log.played.flat().map(Number).join('')}/${log.error ?? ''}`)
  const planned = items.reduce((sum, item) => sum + item.tunes.length, 0)
  const tunesPlayed = log.played.flat().filter(Boolean).length

  return (
    <main className="screen">
      <h1 className="title">Done for tonight</h1>
      <div className="streak-figures">
        <Figure value={progress.state === 'ready' ? String(progress.value.streaks.current) : '…'}
          label="nights in a row" accent />
        <Figure value={minutesAndSeconds(secondsPlayed(items, log.played))} label="played" />
        <Figure value={`${tunesPlayed} of ${planned}`} label="tunes" />
      </div>

      <h2 className="block-label group-heading">What was logged</h2>
      <ul className="hairline-list">
        {items.map((item, i) => {
          const flags = log.played[i] ?? []
          const count = flags.filter(Boolean).length
          const state = count === flags.length ? 'played' : count === 0 ? 'skipped' : 'part'
          const correct = () => item.tunes.forEach((_, t) => log.mark(i, t, state !== 'played'))
          return (
            <li key={i}>
              <button type="button" className="logged-row" onClick={correct}
                aria-label={`${item.name}: ${state === 'part' ? 'part played' : state}. Tap to change`}>
                <ItemTick state={state} />
                <span className="logged-text">
                  <span>{item.name}</span>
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

      {log.error && <p role="alert">Couldn't save that: {log.error}</p>}
      {progress.state === 'ready' && progress.value.nextPlan && (
        <p className="secondary">Next time: {progress.value.nextPlan.name}</p>
      )}

      <button type="button" className="primary-button" onClick={onFinish}>Done</button>
      <button type="button" className="link-button back-link" onClick={onBack}>Back to the session</button>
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
