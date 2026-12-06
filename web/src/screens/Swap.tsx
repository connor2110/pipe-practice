import { useState } from 'react'
import { api, type Item, type ItemTune } from '../api'
import { sinceLastPlayed } from '../format'
import { useLoad } from '../useLoad'
import { Failed } from '../Waiting'

/**
 * Swap a tune (DESIGN.md): the piper's other tunes of the same type, fewest plays first, with the
 * same figures as Repertoire. A tune already in tonight's session says so, and picking it trades
 * the two. Paused tunes are grey and can't be picked. Only tonight changes, never the plan.
 */
export function Swap({ date, item, items, tune: chosen, onPick, onCancel }: {
  date: string
  item: Item
  items: Item[]
  /** The tune to swap, when the piper has already said which (from Tonight's overview). */
  tune?: number
  onPick: (tune: number, picked: ItemTune) => void
  onCancel: () => void
}) {
  // With one tune there's nothing to choose; with several, which one to swap first.
  const [which, setWhich] = useState<number | null>(chosen ?? (item.tunes.length === 1 ? 0 : null))
  const loaded = useLoad(() => Promise.all([api.progress(date), api.tunes()]), date)

  if (which === null) {
    return (
      <main className="screen">
        <button type="button" className="link-button" onClick={onCancel}>Back</button>
        <h1 className="title">Swap a tune</h1>
        <p className="secondary">Which one?</p>
        <ul className="hairline-list">
          {item.tunes.map((tune, t) => (
            <li key={`${tune.id}-${t}`}>
              <button type="button" className="tune-row row-button" onClick={() => setWhich(t)}>
                <span className="tune-name">{tune.name}</span>
              </button>
            </li>
          ))}
        </ul>
      </main>
    )
  }
  const current = item.tunes[which]
  if (current === undefined) return null
  if (loaded.state !== 'ready') {
    return (
      <main className="screen" aria-busy={loaded.state === 'loading'}>
        {loaded.state === 'failed' && <Failed message={loaded.message} retry={loaded.retry} />}
      </main>
    )
  }
  const [progress, tunes] = loaded.value
  const tonight = new Set(items.filter((it) => it.kind !== 'FIXED_SET').flatMap((it) => it.tunes.map((t) => t.id)))
  const lengths = new Map(tunes.map((tune) => [tune.id, tune.lengthSeconds]))
  const others = progress.tunes
    .filter((tune) => tune.type === current.type && tune.id !== current.id)
    .sort((a, b) => a.plays - b.plays)

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={onCancel}>Back</button>
      <h1 className="title">Swap a tune</h1>
      <p className="secondary">In place of <span className="tune-name">{current.name}</span> tonight</p>
      {others.length === 0 && <p>There's no other tune of this type in your repertoire.</p>}
      <ul className="hairline-list">
        {others.map((tune) => (
          <li key={tune.id}>
            <button type="button" className={`tune-row row-button${tune.inRotation ? '' : ' paused'}`}
              disabled={!tune.inRotation}
              onClick={() => onPick(which, { id: tune.id, name: tune.name, type: tune.type, lengthSeconds: lengths.get(tune.id) ?? 0 })}>
              <span className="block-text">
                <span className="tune-name">{tune.name}</span>
                {tonight.has(tune.id) && <span className="secondary block-detail">In tonight's session: they'll trade places</span>}
              </span>
              <span className="secondary figures tune-figures">
                {tune.inRotation ? `${tune.plays}, ${sinceLastPlayed(tune.lastPlayed, date)}` : 'Paused'}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </main>
  )
}
