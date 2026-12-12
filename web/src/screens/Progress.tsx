import { useState } from 'react'
import { api, type TuneProgress } from '../api'
import { typeHeading } from '../format'
import { useLoad } from '../useLoad'
import { Calendar } from './Calendar'
import { NightLog } from './NightLog'
import { Settings } from './Settings'
import { Failed, PlaceholderRows } from '../Waiting'

/**
 * Progress: the streak as two large figures and, under them (beside them on a wide screen), the
 * practice calendar; then plays in the last 4 weeks, one bar per tune, grouped by type. Bars of
 * tunes that are behind are gold. Tapping a practised date in the calendar opens that night's log.
 */
export function Progress({ date }: { date: string }) {
  const [settings, setSettings] = useState(false)
  // A night opened from the calendar.
  const [night, setNight] = useState<string | null>(null)
  const loaded = useLoad(() => Promise.all([api.progress(date), api.tuneTypes()]), date)
  if (settings) {
    return <Settings date={date} onClose={() => setSettings(false)} />
  }

  if (loaded.state === 'loading') {
    // A list loading: placeholder rows, no loader (DESIGN.md).
    return <main className="screen" aria-busy="true"><h1 className="title main-title">Progress</h1><PlaceholderRows /></main>
  }
  if (loaded.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title main-title">Progress</h1>
        <Failed message={loaded.message} retry={loaded.retry} />
      </main>
    )
  }
  const [progress, types] = loaded.value
  if (night !== null) {
    return <NightLog date={night} progress={progress} onBack={() => setNight(null)} />
  }
  const most = Math.max(1, ...progress.tunes.map((tune) => tune.plays))
  return (
    <main className="screen">
      <div className="title-row">
        <h1 className="title main-title">Progress</h1>
        <button type="button" className="link-button" onClick={() => setSettings(true)}>Settings</button>
      </div>
      <div className="progress-top">
      <div className="streak-figures">
        <div>
          <span className={`big-figure figures${progress.streaks.current === 0 ? ' secondary' : ''}`}>
            {progress.streaks.current}
          </span>
          <span className="secondary">nights in a row</span>
        </div>
        <div>
          <span className="big-figure figures secondary">{progress.streaks.longest}</span>
          <span className="secondary">longest run</span>
        </div>
      </div>
      <Calendar date={date} onOpen={setNight} />
      </div>
      {progress.streaks.longest === 0 && (
        <p className="secondary">After your first session, your plays and streak show here.</p>
      )}
      {types.map((type) => {
        const tunes = progress.tunes.filter((tune) => tune.type === type.type && tune.inRotation)
        return tunes.length === 0 ? null : (
          <section key={type.type} aria-label={typeHeading(type)}>
            <h2 className="block-label group-heading">{typeHeading(type)}</h2>
            <ul className="hairline-list">
              {tunes.map((tune) => <Bar key={tune.id} tune={tune} most={most} />)}
            </ul>
          </section>
        )
      })}
    </main>
  )
}

function Bar({ tune, most }: { tune: TuneProgress; most: number }) {
  return (
    <li className="bar-row">
      <span className="bar-name">{tune.name}</span>
      <span className="bar-track" aria-hidden="true">
        <span className={`bar${tune.behind ? ' bar-behind' : ''}`} style={{ width: `${(tune.plays / most) * 100}%` }} />
      </span>
      <span className="figures">{tune.plays}</span>
      {tune.behind && <span className="visually-hidden">, behind</span>}
    </li>
  )
}
