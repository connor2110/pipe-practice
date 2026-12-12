import { useState } from 'react'
import { friendlyError, api, type TuneType, type TuneTypeInfo, type UnlistedName } from '../api'
import { longDate, titleCase } from '../format'
import { useLoad } from '../useLoad'
import { Failed, PlaceholderRows } from '../Waiting'

/**
 * Tune names to review (PLAN.md, "Learn from the names pipers type"): the names pipers added that
 * the catalogue doesn't have, most added first. Each can be added to the catalogue, with its
 * spelling or type put right first, or dismissed. Names added here live only in the database, so
 * they can be downloaded to add to the private file the catalogue is loaded from. From release 3
 * this is for an admin only.
 */
export function TuneNameReview() {
  const loaded = useLoad(() => Promise.all([api.unlistedNames(), api.tuneTypes()]), 'unlisted')
  // Rows added or dismissed this visit, by their key: they leave the list.
  const [done, setDone] = useState<ReadonlySet<string>>(new Set())
  const [problem, setProblem] = useState<string | null>(null)

  async function act(row: UnlistedName, add: { name: string; type: TuneType; instead?: boolean } | null) {
    try {
      if (add !== null) await api.addToCatalogue(add)
      await api.dismissUnlisted({ name: row.name, type: row.type })
      setDone(new Set([...done, rowKey(row)]))
      setProblem(null)
    } catch (error) {
      setProblem(friendlyError(error))
    }
  }

  return (
    // A column of the Admin tab (builder note 56): its own heading, and a long list scrolls inside it.
    <section className="admin-column" aria-label="Tune Names to Review">
      <h2 className="block-label group-heading">Tune Names to Review</h2>
      <p className="secondary">
        Names pipers added that aren't in the catalogue, most added first. Add one to suggest it to
        everyone, putting its spelling or type right first, or dismiss it.
      </p>
      {problem && <p role="alert">{problem}</p>}
      {loaded.state === 'loading' && <PlaceholderRows rows={3} />}
      {loaded.state === 'failed' && <Failed message={loaded.message} retry={loaded.retry} />}
      {loaded.state === 'ready' && (() => {
        const [names, types] = loaded.value
        const left = names.filter((row) => !done.has(rowKey(row)))
        return left.length === 0
          ? <p>Nothing to review.</p>
          : (
            <ul className="hairline-list">
              {left.map((row) => <ReviewRow key={rowKey(row)} row={row} types={types} onAct={(add) => void act(row, add)} />)}
            </ul>
          )
      })()}
      <p>
        <a className="link-button" href="/api/tune-names/reviewed.csv" download>Download the Names Added Here</a>
      </p>
      <p className="secondary">They live only in this app's database: add them to the catalogue file to keep them.</p>
    </section>
  )
}

function rowKey(row: UnlistedName): string {
  return `${row.type}:${row.name.toLowerCase()}`
}

function ReviewRow({ row, types, onAct }: {
  row: UnlistedName
  types: TuneTypeInfo[]
  onAct: (add: { name: string; type: TuneType; instead?: boolean } | null) => void
}) {
  const [name, setName] = useState(row.name)
  const [type, setType] = useState<TuneType>(row.type)
  const typeName = (t: TuneType) => types.find((info) => info.type === t)?.name ?? t
  const label = `${row.name}, ${typeName(row.type)}`
  // The catalogue's types for this name other than the one chosen here.
  const others = (row.catalogueTypes ?? []).filter((t) => t !== type)
  return (
    <li className="review-row" aria-label={label}>
      <label className="field">
        <span className="field-label">Name</span>
        <input className="text-input" type="text" value={name} onChange={(event) => setName(event.target.value)} />
      </label>
      <label className="field">
        <span className="field-label">Type</span>
        <select className="text-input" value={type} onChange={(event) => setType(event.target.value as TuneType)}>
          {types.map((t) => <option key={t.type} value={t.type}>{titleCase(t.name)}</option>)}
        </select>
      </label>
      <p className="secondary figures">
        Added {row.times} {row.times === 1 ? 'time' : 'times'}, last on {longDate(row.lastAdded)}
      </p>
      {row.alsoTyped && row.alsoTyped.length > 0 && (
        <p className="secondary">Also typed as {row.alsoTyped.join('; ')}. Adding or dismissing covers them all.</p>
      )}
      {others.length > 0 && (
        <p className="secondary">In the catalogue as {others.map(typeName).join(' and ')}.</p>
      )}
      {others.length > 0 ? (
        // The catalogue has it under another type: this one can win (Connor, 11 Dec 2026), or join
        // it, as some tunes are rightly under two.
        <>
          <button type="button" className="second-button" disabled={name.trim() === ''}
            onClick={() => onAct({ name: name.trim(), type, instead: true })}>Use This Type Instead</button>
          <div className="outlined-pair">
            <button type="button" className="chip" disabled={name.trim() === ''}
              onClick={() => onAct({ name: name.trim(), type })}>Add as Another Type</button>
            <button type="button" className="chip" onClick={() => onAct(null)}>Dismiss</button>
          </div>
        </>
      ) : (
        <div className="outlined-pair">
          <button type="button" className="chip" disabled={name.trim() === ''}
            onClick={() => onAct({ name: name.trim(), type })}>Add to Catalogue</button>
          <button type="button" className="chip" onClick={() => onAct(null)}>Dismiss</button>
        </div>
      )}
    </li>
  )
}
