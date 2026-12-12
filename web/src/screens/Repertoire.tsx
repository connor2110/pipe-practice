import { useState } from 'react'
import { api, type FixedSet, type FixedSetProgress, type TuneProgress, type TuneType, type TuneTypeInfo } from '../api'
import { minutesAndSeconds, sinceLastPlayed, typeChip, typeHeading } from '../format'
import { useLoad } from '../useLoad'
import { EditFixedSet } from './EditFixedSet'
import { EditTune } from './EditTune'
import { ArchivedList } from './Archived'
import { Failed, PlaceholderRows } from '../Waiting'

/** What the filter chips show: every type, one type, or the fixed sets. */
type Filter = TuneType | 'ALL' | 'SETS'

type Editing = { kind: 'tune'; id: number | null } | { kind: 'set'; id: number | null } | { kind: 'archived' } | null

/**
 * Repertoire: tunes grouped by type, each with its plays in the last 4 weeks and when it was last
 * played. "Behind" (gold) marks a tune two or more plays short of the top of its type; a paused tune is grey. The
 * "Fixed sets" chip shows the sets, compared only with each other.
 */
export function Repertoire({ date }: { date: string }) {
  // Bumped after a save, so the list loads again.
  const [version, setVersion] = useState(0)
  // Progress and the tune types are the screen; the sets and the tunes' lengths only the fixed
  // sets need, so if those fail, just the fixed sets say so.
  const loaded = useLoad(() => Promise.all([api.progress(date), api.tuneTypes(),
    api.fixedSets().catch(() => null), api.tunes().catch(() => null),
    api.settings().catch(() => null)]), `${date}-${version}`)
  const [filter, setFilter] = useState<Filter>('ALL')
  const [editing, setEditing] = useState<Editing>(null)

  if (loaded.state === 'loading') {
    // A list loading: placeholder rows, no loader (DESIGN.md).
    return <main className="screen" aria-busy="true"><h1 className="title main-title">Repertoire</h1><PlaceholderRows /></main>
  }
  if (loaded.state === 'failed') {
    return (
      <main className="screen">
        <h1 className="title main-title">Repertoire</h1>
        <Failed message={loaded.message} retry={loaded.retry} />
      </main>
    )
  }
  const [progress, types, fixedSets, tunes, settings] = loaded.value
  const advanced = settings?.advanced ?? false
  const tuneKeys = advanced && (settings?.tuneKeys ?? false)
  // Focus tunes, tagged while Advanced is on.
  const focus = new Set(advanced && tunes !== null ? tunes.filter((tune) => tune.focus).map((tune) => tune.id) : [])
  const close = (changed: boolean) => {
    setEditing(null)
    if (changed) setVersion(version + 1)
  }
  if (editing?.kind === 'archived') {
    return <ArchivedList onClose={close} />
  }
  const archivedLink = (
    <button type="button" className="link-button archived-link" onClick={() => setEditing({ kind: 'archived' })}>Archived</button>
  )
  if (editing?.kind === 'tune') {
    const recent = progress.tunes.find((tune) => tune.id === editing.id)
    // The sets it's in, for the delete sheet; null if they didn't load.
    const inSets = fixedSets === null ? null
      : fixedSets.filter((set) => editing.id !== null && set.tuneIds.includes(editing.id)).map((set) => set.name)
    return <EditTune tuneId={editing.id} types={types} recent={recent} inSets={inSets} date={date} advanced={advanced}
      tuneKeys={tuneKeys}
      onClose={close} />
  }
  const setsMissing = (
    <p role="alert">Couldn't load your fixed sets just now. Your tunes are all here; try again in a moment.</p>
  )
  if (editing?.kind === 'set' && (fixedSets === null || tunes === null)) {
    return <main className="screen"><h1 className="title main-title">Repertoire</h1>{setsMissing}</main>
  }
  if (editing?.kind === 'set' && fixedSets !== null && tunes !== null) {
    const set = fixedSets.find((s) => s.id === editing.id) ?? null
    return <EditFixedSet set={set} tunes={progress.tunes} types={types} date={date} onClose={close}
      lengths={new Map(tunes.map((tune) => [tune.id, tune.lengthSeconds]))} />
  }

  const addTune = (words: string) => (
    <button type="button" className="chip add-tune" onClick={() => setEditing({ kind: 'tune', id: null })}>{words}</button>
  )
  if (progress.tunes.length === 0) {
    return (
      <main className="screen">
        <h1 className="title main-title">Repertoire</h1>
        <p className="tune-name">No tunes yet.</p>
        <p className="secondary">Add the tunes you play, and Birl will share your practice out between them.</p>
        {addTune('Add a tune')}
        {archivedLink}
      </main>
    )
  }
  return (
    <main className="screen">
      <div className="title-row">
        <h1 className="title main-title">Repertoire</h1>
        {filter === 'SETS'
          ? <button type="button" className="chip add-tune" onClick={() => setEditing({ kind: 'set', id: null })}>Add a set</button>
          : addTune('Add tune')}
      </div>
      <div className="chips" role="group" aria-label="Show">
        <button type="button" className="chip" aria-pressed={filter === 'ALL'} onClick={() => setFilter('ALL')}>All</button>
        {types.filter((type) => progress.tunes.some((tune) => tune.type === type.type)).map((type) => (
          <button key={type.type} type="button" className="chip" aria-pressed={filter === type.type}
            onClick={() => setFilter(type.type)}>
            {typeChip(type)}
          </button>
        ))}
        <button type="button" className="chip" aria-pressed={filter === 'SETS'} onClick={() => setFilter('SETS')}>
          Fixed sets
        </button>
      </div>
      {filter === 'SETS' ? (
        fixedSets === null ? setsMissing : (
          <FixedSets sets={fixedSets} progress={progress.fixedSets} tunes={progress.tunes} date={date}
            onOpen={(id) => setEditing({ kind: 'set', id })} />
        )
      ) : (
        types.filter((type) => filter === 'ALL' || type.type === filter).map((type) => (
          <TypeGroup key={type.type} type={type} date={date} focus={focus} onOpen={(id) => setEditing({ kind: 'tune', id })}
            tunes={progress.tunes.filter((tune) => tune.type === type.type)} />
        ))
      )}
      {archivedLink}
    </main>
  )
}

function TypeGroup({ type, tunes, date, focus, onOpen }: {
  type: TuneTypeInfo
  tunes: TuneProgress[]
  date: string
  /** The focus tunes, by id. */
  focus: ReadonlySet<number>
  onOpen: (id: number) => void
}) {
  if (tunes.length === 0) {
    return null
  }
  return (
    <section aria-label={typeHeading(type)}>
      <h2 className="block-label group-heading">{typeHeading(type)}</h2>
      <ul className="hairline-list">
        {tunes.map((tune) => (
          <li key={tune.id}>
            <button type="button" className={`tune-row row-button${tune.inRotation ? '' : ' paused'}`}
              onClick={() => onOpen(tune.id)}>
              <span className="tune-name">{tune.name}</span>
              {focus.has(tune.id) && <span className="tag tag-focus">Focus</span>}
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

/** The fixed sets: each with its tunes (or how many and how long), plays, last played, Behind or Paused. */
function FixedSets({ sets, progress, tunes, date, onOpen }: {
  sets: FixedSet[]
  progress: FixedSetProgress[]
  tunes: TuneProgress[]
  date: string
  onOpen: (id: number) => void
}) {
  if (sets.length === 0) {
    return <p className="secondary">No fixed sets yet. A fixed set is a medley or another group of your own tunes, always played together, in order.</p>
  }
  const names = new Map(tunes.map((tune) => [tune.id, tune.name]))
  return (
    <section aria-label="Fixed sets">
      <ul className="hairline-list">
        {sets.map((set) => {
          const figures = progress.find((p) => p.id === set.id)
          const contents = set.tuneIds.length > 3
            ? `${set.tuneIds.length} tunes, ${minutesAndSeconds(set.lengthSeconds)}`
            : set.tuneIds.map((id) => names.get(id)
              ?? `${set.archivedTunes?.find((tune) => tune.id === id)?.name ?? 'A tune'} (archived)`).join(', ')
          return (
            <li key={set.id}>
              <button type="button" className={`tune-row row-button${set.inRotation ? '' : ' paused'}`}
                onClick={() => onOpen(set.id)}>
                <span className="block-text">
                  <span className="tune-name">{set.name}</span>
                  <span className="secondary block-detail">{contents}</span>
                </span>
                {figures?.behind && <span className="tag tag-gold">Behind</span>}
                <span className="secondary figures tune-figures">
                  {set.inRotation ? `${figures?.plays ?? 0}, ${sinceLastPlayed(figures?.lastPlayed ?? null, date)}` : 'Paused'}
                </span>
              </button>
            </li>
          )
        })}
      </ul>
    </section>
  )
}
