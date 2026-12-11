import { useState } from 'react'
import { ArrowDown, ArrowUp, GripVertical } from 'lucide-react'
import { friendlyError, api, type FixedSet, type TuneProgress, type TuneTypeInfo } from '../api'
import { minutesAndSeconds, sinceLastPlayed, typeHeading } from '../format'
import { Sheet } from '../Sheet'
import { moved, useReorder } from '../useReorder'

/**
 * Add or edit a fixed set (DESIGN.md "Edit a fixed set"): its name, its tunes in playing order
 * (move, remove), "Add a tune from your repertoire", its total length, its own "In rotation"
 * switch (pausing a set doesn't pause its tunes), Delete and Save.
 */
export function EditFixedSet({ set, tunes, types, lengths, date, onClose }: {
  set: FixedSet | null
  tunes: TuneProgress[]
  types: TuneTypeInfo[]
  /** Each tune's length in seconds, by id. */
  lengths: Map<number, number>
  date: string
  onClose: (changed: boolean) => void
}) {
  const [name, setName] = useState(set?.name ?? '')
  const [tuneIds, setTuneIds] = useState<number[]>(set?.tuneIds ?? [])
  const [inRotation, setInRotation] = useState(set?.inRotation ?? true)
  const [choosing, setChoosing] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  const [confirming, setConfirming] = useState(false)
  const byId = new Map(tunes.map((tune) => [tune.id, tune]))
  // Archived tunes keep their place in the set; the set is played without them.
  const archived = new Map((set?.archivedTunes ?? []).map((tune) => [tune.id, tune.name]))
  const total = tuneIds.reduce((sum, id) => sum + (lengths.get(id) ?? 0), 0)

  function move(index: number, by: number) {
    setTuneIds(moved(tuneIds, index, index + by))
  }
  const reorder = useReorder({
    count: tuneIds.length,
    onMove: (from, to) => setTuneIds(moved(tuneIds, from, to)),
    describe: (index) => byId.get(tuneIds[index] ?? -1)?.name ?? 'A tune',
  })

  // While a save is on its way: "Saving…", and it can't be pressed twice (DESIGN.md).
  const [saving, setSaving] = useState(false)

  async function save() {
    if (saving) return
    setSaving(true)
    try {
      const body = { name: name.trim(), tuneIds, inRotation }
      await (set ? api.changeFixedSet(set.id, body, set.version) : api.addFixedSet(body))
      onClose(true)
    } catch (error) {
      setSaving(false)
      setProblem(friendlyError(error))
    }
  }

  async function remove() {
    if (!set) return
    try {
      await api.archive('fixed-sets', set.id)
      onClose(true)
    } catch (error) {
      setConfirming(false)
      setProblem(friendlyError(error))
    }
  }

  /** "Pause it instead": the set as it was saved, out of rotation. */
  async function pause() {
    if (!set) return
    try {
      await api.changeFixedSet(set.id, { name: set.name, tuneIds: set.tuneIds, inRotation: false }, set.version)
      onClose(true)
    } catch (error) {
      setConfirming(false)
      setProblem(friendlyError(error))
    }
  }

  if (choosing) {
    return <ChooseTune tunes={tunes} types={types} date={date} onChoose={(id) => {
      if (id !== null) setTuneIds([...tuneIds, id])
      setChoosing(false)
    }} />
  }

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={() => onClose(false)}>Back to Repertoire</button>
      <h1 className="title">{set ? 'Edit fixed set' : 'Add a fixed set'}</h1>
      <label className="field">
        <span className="field-label">Name</span>
        <input className="text-input tune-name" type="text" value={name} onChange={(event) => setName(event.target.value)} />
      </label>

      <div className="item-heading">
        <h2 className="block-label">Tunes, in playing order</h2>
        <span className="secondary figures item-time">{minutesAndSeconds(total)}</span>
      </div>
      <ol className="hairline-list">
        {tuneIds.map((id, index) => {
          const tune = byId.get(id)
          const tuneName = tune?.name ?? archived.get(id) ?? 'A tune'
          return (
            <li key={`${id}-${index}`} className="block-row" {...reorder.row(index)}>
              <button type="button" className="grip" aria-label={`Move ${tuneName}`} {...reorder.grip(index)}>
                <GripVertical size={20} aria-hidden="true" />
              </button>
              <span className="block-text">
                <span className="tune-name">{tuneName}</span>
                {archived.has(id) && <span className="secondary block-detail">Archived: played without it</span>}
              </span>
              <span className="stepper">
                <button type="button" className="chip" aria-label={`Move ${tuneName} up`} disabled={index === 0}
                  onClick={() => move(index, -1)}><ArrowUp size={18} aria-hidden="true" /></button>
                <button type="button" className="chip" aria-label={`Move ${tuneName} down`}
                  disabled={index === tuneIds.length - 1} onClick={() => move(index, 1)}>
                  <ArrowDown size={18} aria-hidden="true" />
                </button>
              </span>
              <button type="button" className="link-button" aria-label={`Remove ${tuneName}`}
                onClick={() => setTuneIds(tuneIds.filter((_, i) => i !== index))}>Remove</button>
            </li>
          )
        })}
      </ol>
      {reorder.announcer}
      <button type="button" className="chip add-block" onClick={() => setChoosing(true)}>Add a tune from your repertoire</button>

      <label className="field switch-row">
        <span>In rotation</span>
        <input type="checkbox" role="switch" checked={inRotation} onChange={(event) => setInRotation(event.target.checked)} />
      </label>
      {!inRotation && <p className="secondary">Paused: the set won't be recommended. Its tunes still are, on their own.</p>}

      {problem && <p role="alert">{problem}</p>}
      <button type="button" className="primary-button" disabled={saving || name.trim() === '' || tuneIds.length === 0}
        onClick={save}>
        {saving ? 'Saving…' : 'Save'}
      </button>
      {set && !confirming && (
        <button type="button" className="link-button delete-link" onClick={() => setConfirming(true)}>Archive this set</button>
      )}
      {set && confirming && (
        <Sheet title={`Archive ${set.name}?`} onClose={() => setConfirming(false)}>
          <p>It leaves your repertoire and Birl&apos;s recommendations; its tunes stay. You can restore it from
            Archived, at the foot of Repertoire. The nights you&apos;ve already played it on still count towards
            your streak.</p>
          {set.inRotation && <button type="button" className="primary-button" onClick={pause}>Pause it instead</button>}
          <div className="outlined-pair">
            <button type="button" className="chip" onClick={remove}>Archive</button>
            <button type="button" className="chip" onClick={() => setConfirming(false)}>Cancel</button>
          </div>
        </Sheet>
      )}
    </main>
  )
}

/**
 * Choosing a tune for the set: the piper's tunes by type, fewest plays first, with the same plays
 * and last-played figures as Repertoire. Paused tunes are grey but can still go in a set.
 */
function ChooseTune({ tunes, types, date, onChoose }: {
  tunes: TuneProgress[]
  types: TuneTypeInfo[]
  date: string
  onChoose: (id: number | null) => void
}) {
  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={() => onChoose(null)}>Back to the set</button>
      <h1 className="title">Add a tune</h1>
      {types.map((type) => {
        const ofType = tunes.filter((tune) => tune.type === type.type).sort((a, b) => a.plays - b.plays)
        return ofType.length === 0 ? null : (
          <section key={type.type} aria-label={typeHeading(type)}>
            <h2 className="block-label group-heading">{typeHeading(type)}</h2>
            <ul className="hairline-list">
              {ofType.map((tune) => (
                <li key={tune.id}>
                  <button type="button" className={`tune-row row-button${tune.inRotation ? '' : ' paused'}`}
                    onClick={() => onChoose(tune.id)}>
                    <span className="tune-name">{tune.name}</span>
                    <span className="secondary figures tune-figures">
                      {tune.inRotation ? `${tune.plays}, ${sinceLastPlayed(tune.lastPlayed, date)}` : 'Paused'}
                    </span>
                  </button>
                </li>
              ))}
            </ul>
          </section>
        )
      })}
    </main>
  )
}
