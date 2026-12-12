import { useEffect, useState } from 'react'
import { api, friendlyError, type FeedbackList } from '../api'
import { useLoad } from '../useLoad'
import { useOnline } from '../useOnline'
import { Failed, PlaceholderRows } from '../Waiting'

/** The longest feedback, as the API takes it. */
const MAX_WORDS = 2000
/** What's being written, kept on the phone until it's sent (builder note 63: never lose it). */
const DRAFT = 'birl.feedback.draft'

function readDraft(): string {
  try {
    return localStorage.getItem(DRAFT) ?? ''
  } catch {
    return ''
  }
}

function writeDraft(words: string): void {
  try {
    if (words === '') localStorage.removeItem(DRAFT)
    else localStorage.setItem(DRAFT, words)
  } catch {
    // Storage off: the words stay on the screen while it's open.
  }
}

/**
 * Send Feedback (builder note 63; DESIGN.md, "Send Feedback"): one text box, up to 2,000
 * characters with a count, "Send Feedback" and "Cancel". It goes with the piper's name, email and
 * the app's version, and nothing from their tunes or log. What's typed is kept on the phone until
 * it's sent: offline, or after a failed send, nothing is lost.
 */
export function FeedbackForm({ onSent, onCancel }: { onSent: () => void; onCancel: () => void }) {
  const { online } = useOnline()
  const [words, setWords] = useState(readDraft)
  const [sending, setSending] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  useEffect(() => writeDraft(words), [words])

  const ready = words.trim() !== '' && words.length <= MAX_WORDS && online && !sending

  async function send() {
    if (!ready) return
    setSending(true)
    setProblem(null)
    try {
      await api.sendFeedback({ words, appVersion: __APP_VERSION__ })
      writeDraft('')
      onSent()
    } catch (error) {
      setProblem(`${friendlyError(error)} Your words are still here.`)
      setSending(false)
    }
  }

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={onCancel}>Back to Settings</button>
      <h1 className="title">Send Feedback</h1>
      <label className="field">
        <span className="field-label">Your Feedback</span>
        <textarea className="text-input feedback-box" rows={8} maxLength={MAX_WORDS} value={words}
          onChange={(event) => setWords(event.target.value)} />
      </label>
      <p className="secondary figures feedback-count">{words.length.toLocaleString('en-GB')} of 2,000</p>
      <p className="secondary">
        Sent with your name and email, so Connor can reply, and the version of Birl you're using. Nothing from your
        tunes or your log.
      </p>
      {!online && <p role="status">You're offline. Your words are kept here until you're back.</p>}
      {problem && <p role="alert">{problem}</p>}
      <button type="button" className="primary-button" disabled={!ready} onClick={() => void send()}>
        {sending ? 'Sending…' : 'Send Feedback'}
      </button>
      <button type="button" className="second-button" disabled={sending} onClick={onCancel}>Cancel</button>
    </main>
  )
}

/** "12 Dec 2026, 17:05": when it was sent, in UK time. */
function sentAt(iso: string): string {
  return new Date(iso).toLocaleString('en-GB', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit',
    minute: '2-digit', timeZone: 'Europe/London' })
}

/**
 * Feedback on the Admin tab (builder note 63), between Pipers and the two columns: what's still to
 * read, newest first, each with who sent it (to reply), when, the app's version and the words, as
 * plain text; "Done" takes it off the list (kept, marked read). The heading counts what's left.
 */
export function FeedbackAdmin() {
  const loaded = useLoad(() => api.feedback(), 'admin-feedback')
  const [done, setDone] = useState<ReadonlySet<number>>(new Set())
  const [problem, setProblem] = useState<string | null>(null)

  async function markDone(id: number) {
    setProblem(null)
    try {
      await api.feedbackDone(id)
      setDone(new Set([...done, id]))
    } catch (error) {
      setProblem(friendlyError(error))
    }
  }

  const left: FeedbackList['feedback'] = loaded.state === 'ready' ? loaded.value.feedback.filter((one) => !done.has(one.id)) : []
  return (
    <section className="admin-feedback" aria-label="Feedback">
      <h2 className="block-label group-heading">
        Feedback{loaded.state === 'ready' && <span className="secondary figures admin-total"> {left.length}</span>}
      </h2>
      {loaded.state === 'loading' && <PlaceholderRows rows={2} />}
      {loaded.state === 'failed' && <Failed message={loaded.message} retry={loaded.retry} />}
      {problem && <p role="alert">{problem}</p>}
      {loaded.state === 'ready' && (left.length === 0 ? <p className="secondary">Nothing to read.</p> : (
        <ul className="hairline-list">
          {left.map((one) => (
            <li key={one.id} className="feedback-item" aria-label={`Feedback from ${one.name ?? one.email ?? 'a piper'}`}>
              <div className="action-row">
                <span className="action-words">
                  <span>{one.name ?? 'No name given'}</span>
                  <span className="secondary action-detail">
                    {one.email ?? 'No email'} · {sentAt(one.sentAt)}{one.appVersion ? ` · version ${one.appVersion}` : ''}
                  </span>
                </span>
                <button type="button" className="chip" onClick={() => void markDone(one.id)}
                  aria-label={`Done with the feedback from ${one.name ?? one.email ?? 'a piper'}`}>Done</button>
              </div>
              {/* Plain text, never HTML: React shows it as typed. */}
              <p className="feedback-words">{one.words}</p>
            </li>
          ))}
        </ul>
      ))}
    </section>
  )
}
