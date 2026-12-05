import { useState } from 'react'
import { api, type TuneProgress, type TuneType, type TuneTypeInfo } from '../api'
import { sinceLastPlayed } from '../format'
import { useLoad } from '../useLoad'
import { EditTune } from './EditTune'

/**
 * Repertoire: tunes grouped by type, each with its plays in the last 4 weeks and when it was last
 * played. "Behind" (gold) marks a tune short of the top of its type; a paused tune is grey.
 */
export function Repertoire({ date }: { date: string }) {
  // Bumped after a save, so the list loads again.
  const [version, setVersion] = useState(0)
  const loaded = useLoad(() => Promise.all([api.progress(date), api.tuneTypes()]), `${date}-${version}`)
  const [filter, setFilter] = useState<TuneType | null>(null)
  // The tune being edited: its id, or 'new' for "Add tune".
  const [editing, setEditing] = useState<number | 'new' | null>(null)

  if (loaded.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (loaded.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title">Repertoire</h1>
        <p role="alert">{loaded.message}</p>
      </main>
    )
  }
  const [progress, types] = loaded.value
  if (editing !== null) {
    const recent = progress.tunes.find((tune) => tune.id === editing)
    return <EditTune tuneId={editing === 'new' ? null : editing} types={types} recent={recent} date={date}
      onClose={(changed) => {
        setEditing(null)
        if (changed) setVersion(version + 1)
      }} />
  }
  const addTune = (words: string) => (
    <button type="button" className="chip add-tune" onClick={() => setEditing('new')}>{words}</button>
  )
  if (progress.tunes.length === 0) {
    return (
      <main className="screen">
        <h1 className="title">Repertoire</h1>
        <p className="tune-name">No tunes yet.</p>
        <p className="secondary">Add the tunes you play, and Birl will share your practice out between them.</p>
        {addTune('Add a tune')}
      </main>
    )
  }
  const shown = types.filter((type) => filter === null || type.type === filter)
  return (
    <main className="screen">
      <div className="title-row">
        <h1 className="title">Repertoire</h1>
        {addTune('Add tune')}
      </div>
      <div className="chips" role="group" aria-label="Show one type">
        <button type="button" className="chip" aria-pressed={filter === null} onClick={() => setFilter(null)}>
          All
        </button>
        {types.filter((type) => progress.tunes.some((tune) => tune.type === type.type)).map((type) => (
          <button key={type.type} type="button" className="chip" aria-pressed={filter === type.type}
            onClick={() => setFilter(type.type)}>
            {type.name}
          </button>
        ))}
      </div>
      {shown.map((type) => (
        <TypeGroup key={type.type} type={type} date={date} onOpen={setEditing}
          tunes={progress.tunes.filter((tune) => tune.type === type.type)} />
      ))}
    </main>
  )
}

function TypeGroup({ type, tunes, date, onOpen }: {
  type: TuneTypeInfo
  tunes: TuneProgress[]
  date: string
  onOpen: (id: number) => void
}) {
  if (tunes.length === 0) {
    return null
  }
  return (
    <section aria-label={type.name}>
      <h2 className="block-label group-heading">{type.name}</h2>
      <ul className="hairline-list">
        {tunes.map((tune) => (
          <li key={tune.id}>
            <button type="button" className={`tune-row row-button${tune.inRotation ? '' : ' paused'}`}
              onClick={() => onOpen(tune.id)}>
              <span className="tune-name">{tune.name}</span>
              {tune.behind && <span className="tag tag-gold">Behind</span>}
              <span className="secondary figures tune-figures">
                {tune.inRotation ? `${tune.plays}, ${sinceLastPlayed(tune.lastPlayed, date)}` : 'Paused'}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </section>
  )
}
