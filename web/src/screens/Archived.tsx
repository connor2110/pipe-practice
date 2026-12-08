import { useState } from 'react'
import { api, friendlyError, type ArchiveKind, type ArchivedItem } from '../api'
import { useLoad } from '../useLoad'
import { Failed, PlaceholderRows } from '../Waiting'

const SECTIONS: { key: 'tunes' | 'fixedSets' | 'formats' | 'plans'; kind: ArchiveKind; title: string }[] = [
  { key: 'tunes', kind: 'tunes', title: 'Tunes' },
  { key: 'fixedSets', kind: 'fixed-sets', title: 'Fixed sets' },
  { key: 'formats', kind: 'formats', title: 'Formats' },
  { key: 'plans', kind: 'plans', title: 'Plans' },
]

/**
 * "Archived" (builder note 33; the planning session's design, at the foot of Repertoire): the
 * tunes, sets, formats and plans the piper has archived, each with "Restore", which brings it back
 * as it was. Nothing here is deleted: only the account is.
 */
export function ArchivedList({ onClose }: { onClose: (changed: boolean) => void }) {
  const [version, setVersion] = useState(0)
  const loaded = useLoad(() => api.archived(), `archived-${version}`)
  const [restoring, setRestoring] = useState<string | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const [restored, setRestored] = useState(false)

  async function restore(kind: ArchiveKind, item: ArchivedItem) {
    setRestoring(`${kind}-${item.id}`)
    setProblem(null)
    try {
      await api.restore(kind, item.id)
      setRestored(true)
      setVersion((now) => now + 1)
    } catch (error) {
      setProblem(friendlyError(error))
    } finally {
      setRestoring(null)
    }
  }

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={() => onClose(restored)}>Back to Repertoire</button>
      <h1 className="title">Archived</h1>
      <p className="secondary">Out of your lists and Birl&apos;s recommendations, kept as they were. Restore brings one back.</p>
      {problem && <p role="alert">{problem}</p>}
      {loaded.state === 'loading' && <PlaceholderRows rows={3} />}
      {loaded.state === 'failed' && <Failed message={loaded.message} retry={loaded.retry} />}
      {loaded.state === 'ready' && SECTIONS.every((section) => loaded.value[section.key].length === 0) && (
        <p>Nothing archived.</p>
      )}
      {loaded.state === 'ready' && SECTIONS.map((section) => {
        const items = loaded.value[section.key]
        return items.length === 0 ? null : (
          <section key={section.key} aria-label={section.title}>
            <h2 className="block-label group-heading">{section.title}</h2>
            <ul className="hairline-list">
              {items.map((item) => (
                <li key={item.id} className="assistant-row">
                  <span className="tune-name">{item.name}</span>
                  <button type="button" className="chip" aria-label={`Restore ${item.name}`}
                    disabled={restoring !== null} onClick={() => void restore(section.kind, item)}>
                    {restoring === `${section.kind}-${item.id}` ? 'Restoring…' : 'Restore'}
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
