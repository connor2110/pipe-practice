import { useState } from 'react'
import { longDate } from '../format'
import { markSeen, newestIsNew, WHATS_NEW, type WhatsNewEntry } from '../whats-new'

/**
 * "What's new" at /whats-new (builder note 59; DESIGN.md, "What's new"): every change to Birl a
 * piper would notice, newest first, each with its date. The newest is marked "New" until it's been
 * seen; opening this list counts as seeing it. Read without signing in or asking the server
 * anything, like the privacy notice. The version at the foot.
 */
export function WhatsNew({ entries = WHATS_NEW }: { entries?: readonly WhatsNewEntry[] }) {
  // Whether the newest is new, read once as the list opens, before opening it marks it seen.
  const [fresh] = useState(() => {
    const isNew = newestIsNew(entries)
    markSeen(entries)
    return isNew
  })
  return (
    <main className="screen">
      <a className="link-button" href="/">Back to Birl</a>
      <h1 className="title">What's new</h1>
      <p className="secondary">Changes to Birl, newest first.</p>
      <ul className="hairline-list">
        {entries.map((entry, index) => (
          <li key={entry.id} className="whats-new-entry">
            <p className="secondary figures">
              {longDate(entry.date)}
              {fresh && index === 0 && <span className="tag tag-focus whats-new-tag">New</span>}
            </p>
            <p>{entry.text}</p>
          </li>
        ))}
      </ul>
      <p className="secondary">Version {__APP_VERSION__}</p>
    </main>
  )
}
