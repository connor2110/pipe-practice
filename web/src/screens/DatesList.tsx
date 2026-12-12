import { useRef, useState } from 'react'
import { api, friendlyError, type ReadyDate } from '../api'
import { ACCEPTED_FILES, AssistantImport } from './Assistant'
import { longDate } from '../format'
import { useLoad } from '../useLoad'
import { Failed, PlaceholderRows } from '../Waiting'
import { DateNote, daysBetween } from './Settings'

/**
 * Settings' Dates tab (builder note 54; DESIGN.md, "Several dates to be ready for" and "Settings in
 * three tabs"): the dates to be ready for, soonest first, each with its days away. A row opens the
 * date to change or remove; "Add a date" opens an empty one; "Send a calendar" sends one to the
 * assistant, which proposes its dates (builder note 54, part 3). No Save on the list: each change
 * saves itself. A date that has passed isn't shown.
 */
export function DatesList({ date }: { date: string }) {
  // Read again after each change, so the list is what the server kept.
  const [round, setRound] = useState(0)
  const loaded = useLoad(() => api.dates(), `dates-${round}`)
  // The date open to change: a kept one, a new one, or none (the list).
  const [open, setOpen] = useState<ReadyDate | 'new' | null>(null)
  // "Send a calendar": only with the assistant on. Unknown, it isn't offered.
  const assistant = useLoad(() => api.assistant().catch(() => null), 'dates-assistant')
  const [calendar, setCalendar] = useState<File | null>(null)
  const picker = useRef<HTMLInputElement>(null)

  if (loaded.state === 'loading') {
    return <PlaceholderRows rows={2} />
  }
  if (loaded.state === 'failed') {
    return <Failed message={loaded.message} retry={loaded.retry} />
  }
  if (open !== null) {
    return (
      <DateEditor date={date} editing={open === 'new' ? null : open}
        onDone={() => {
          setOpen(null)
          setRound((n) => n + 1)
        }}
        onCancel={() => setOpen(null)} />
    )
  }
  const coming = loaded.value.filter((kept) => kept.day >= date)
    .sort((a, b) => a.day.localeCompare(b.day) || a.name.localeCompare(b.name))
  return (
    <section className="settings-row" aria-label="Dates to be ready for">
      <h2 className="block-label group-heading">Dates to be ready for</h2>
      {coming.length === 0 ? (
        <p className="secondary">
          None yet. Add a competition or a performance, and every tune and fixed set in rotation gets a play in the
          fortnight before it.
        </p>
      ) : (
        <ul className="hairline-list">
          {coming.map((kept) => (
            <li key={kept.id}>
              <button type="button" className="tune-row row-button" onClick={() => setOpen(kept)}>
                <span className="tune-name">{kept.name}</span>
                <span className="secondary figures tune-figures">{longDate(kept.day)}, {away(date, kept.day)}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
      <button type="button" className="second-button" onClick={() => setOpen('new')}>Add a date</button>
      {assistant.state === 'ready' && assistant.value?.enabled === true && (
        <>
          <button type="button" className="second-button" onClick={() => picker.current?.click()}>Send a calendar</button>
          <input ref={picker} type="file" accept={ACCEPTED_FILES} hidden aria-label="Calendar" onChange={(event) => {
            setCalendar(event.target.files?.[0] ?? null)
            event.target.value = ''
          }} />
        </>
      )}
      {calendar !== null && assistant.state === 'ready' && (
        <AssistantImport file={calendar} allowance={assistant.value?.allowance ?? null}
          onChanged={() => setRound((n) => n + 1)} onClose={() => setCalendar(null)} />
      )}
    </section>
  )
}

/** "Today", "Tomorrow" or "12 days away". */
export function away(from: string, to: string): string {
  const days = daysBetween(from, to)
  if (days === 0) return 'today'
  if (days === 1) return 'tomorrow'
  return `${days} days away`
}

/** One date, to add, change or remove: saved as soon as it's done, with nothing else. */
function DateEditor({ date, editing, onDone, onCancel }: {
  date: string
  /** The date being changed, or null for a new one. */
  editing: ReadyDate | null
  onDone: () => void
  onCancel: () => void
}) {
  const [name, setName] = useState(editing?.name ?? '')
  const [day, setDay] = useState(editing?.day ?? '')
  const [problem, setProblem] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const ready = name.trim() !== '' && day !== ''

  async function run(change: () => Promise<unknown>) {
    if (saving) return
    setSaving(true)
    try {
      await change()
      onDone()
    } catch (error) {
      setProblem(friendlyError(error))
      setSaving(false)
    }
  }

  const asked = { name: name.trim(), day }
  return (
    <section className="settings-row" aria-label={editing === null ? 'Add a date' : 'Change a date'}>
      <h2 className="block-label group-heading">{editing === null ? 'Add a date' : 'A date to be ready for'}</h2>
      <label className="field">
        <span className="field-label">Name</span>
        <input className="text-input" type="text" value={name} maxLength={100} placeholder="Winter competition"
          onChange={(event) => setName(event.target.value)} />
      </label>
      <label className="field">
        <span className="field-label">Date</span>
        <input className="text-input" type="date" value={day} onChange={(event) => setDay(event.target.value)} />
      </label>
      {day !== '' && <DateNote date={date} target={day} />}
      {!ready && (name !== '' || day !== '') && (
        <p className="secondary">{day === '' ? 'Choose the date as well.' : 'Give the date a name.'}</p>
      )}
      {problem && <p role="alert">{problem}</p>}
      <button type="button" className="primary-button" disabled={saving || !ready}
        onClick={() => run(() => editing === null ? api.addDate(asked) : api.changeDate(editing.id, asked, editing.version))}>
        {saving ? 'Saving…' : editing === null ? 'Add the date' : 'Save the date'}
      </button>
      <div className="button-row">
        {editing !== null && (
          <button type="button" className="link-button" disabled={saving}
            onClick={() => run(() => api.removeDate(editing.id, editing.version))}>Remove the date</button>
        )}
        <button type="button" className="link-button" disabled={saving} onClick={onCancel}>Cancel</button>
      </div>
    </section>
  )
}
