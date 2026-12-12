import { useState } from 'react'
import { api } from '../api'
import { useLoad } from '../useLoad'
import { Failed, PlaceholderRows } from '../Waiting'

/** What the assistant proposed, in a line: the tunes and their types, or the kind of change. */
export function proposedLine(proposals: string): string {
  try {
    const parsed = JSON.parse(proposals) as { kind: string; tunes?: { tunes: { name: string; type: string | null }[] } | null }[]
    if (parsed.length === 0) return 'Nothing proposed.'
    return parsed.map((proposal) => proposal.tunes
      ? `${proposal.tunes.tunes.length} ${proposal.tunes.tunes.length === 1 ? 'tune' : 'tunes'}: `
        + proposal.tunes.tunes.map((tune) => `${tune.name} (${tune.type ?? 'no type'})`).join(', ')
      : proposal.kind).join('; ')
  } catch {
    return 'Not readable.'
  }
}

/**
 * The tune lists pipers chose to share (Connor, 8 Dec 2026), for the admin to see how imports
 * do on real lists: newest first, each with its file, what the assistant said, and what it
 * proposed. Who shared it isn't shown: the list is what matters. The admin's alone.
 */
export function SharedListsReview() {
  const loaded = useLoad(() => api.sharedLists(), 'shared-lists')
  const [open, setOpen] = useState<ReadonlySet<number>>(new Set())

  return (
    // A column of the Admin tab (builder note 56): its own heading, and a long list scrolls inside it.
    <section className="admin-column" aria-label="Shared tune lists">
      <h2 className="block-label group-heading">Shared tune lists</h2>
      <p className="secondary">Lists pipers chose to share, newest first, with what the assistant made of each.</p>
      {loaded.state === 'loading' && <PlaceholderRows rows={3} />}
      {loaded.state === 'failed' && <Failed message={loaded.message} retry={loaded.retry} />}
      {loaded.state === 'ready' && loaded.value.length === 0 && <p>None shared yet.</p>}
      {loaded.state === 'ready' && loaded.value.length > 0 && (
        <ul className="hairline-list">
          {loaded.value.map((list) => (
            <li key={list.id} className="shared-list">
              <p className="tune-name">{list.fileName}</p>
              <p className="secondary">{new Date(list.sharedAt).toLocaleString('en-GB', { dateStyle: 'medium', timeStyle: 'short' })}</p>
              <p><span className="block-label">The assistant said</span><br />{list.reply}</p>
              <p><span className="block-label">It proposed</span><br />{proposedLine(list.proposals)}</p>
              <div className="button-row">
                <a className="link-button" href={`/api/admin/shared-lists/${list.id}/file`} download>Download the file</a>
                {!list.pdf && !open.has(list.id) && (
                  <button type="button" className="link-button" onClick={() => setOpen(new Set([...open, list.id]))}>
                    Show the list
                  </button>
                )}
              </div>
              {!list.pdf && open.has(list.id) && <pre className="shared-text">{list.text}</pre>}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
