import { api, type Progress } from '../api'
import { longDate } from '../format'
import { useLoad } from '../useLoad'
import { Failed, PlaceholderRows } from '../Waiting'
import { ItemTick } from './Tick'

/**
 * One night's log, opened from the calendar on Progress (DESIGN.md: "as the end-of-session screen
 * shows it"): each item ticked as played, part played or skipped. The log keeps tunes and sets, not
 * the names of items, so an item reads as its set's name or its tunes'.
 */
export function NightLog({ date, progress, onBack }: { date: string; progress: Progress; onBack: () => void }) {
  const loaded = useLoad(() => api.sessionsOn(date), `night-${date}`)
  const tuneName = new Map(progress.tunes.map((tune) => [tune.id, tune.name]))
  const setName = new Map(progress.fixedSets.map((set) => [set.id, set.name]))

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={onBack}>Back to Progress</button>
      <h1 className="title">{longDate(date)}</h1>
      {loaded.state === 'loading' && <PlaceholderRows />}
      {loaded.state === 'failed' && <Failed message={loaded.message} retry={loaded.retry} />}
      {loaded.state === 'ready' && loaded.value.map((session, s) => (
        <section key={session.id} aria-label={loaded.value.length > 1 ? `Session ${s + 1}` : 'What was logged'}>
          {loaded.value.length > 1 && <h2 className="block-label group-heading">Session {s + 1}</h2>}
          <ul className="hairline-list">
            {session.items.map((item, i) => {
              const played = item.tunes.filter((tune) => tune.played).length
              const state = played === item.tunes.length ? 'played' : played === 0 ? 'skipped' : 'part'
              const names = item.tunes.map((tune) => tuneName.get(tune.tuneId) ?? 'A deleted tune')
              const name = item.fixedSetId !== null ? setName.get(item.fixedSetId) ?? 'A fixed set' : names.join(', ')
              const words = state === 'part' ? 'part played' : state
              return (
                <li key={i} className="logged-row" aria-label={`${name}: ${words}`}>
                  <ItemTick state={state} />
                  <span className="logged-text">
                    <span>{name}</span>
                    {state === 'part' && (
                      <span className="secondary logged-detail">
                        Played {names.filter((_, t) => item.tunes[t]?.played).join(', ')}; not{' '}
                        {names.filter((_, t) => !item.tunes[t]?.played).join(', ')}
                      </span>
                    )}
                    {item.fixedSetId !== null && state !== 'part' && <span className="secondary logged-detail">{names.join(', ')}</span>}
                  </span>
                </li>
              )
            })}
          </ul>
        </section>
      ))}
    </main>
  )
}
