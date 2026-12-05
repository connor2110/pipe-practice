import { useState } from 'react'
import { api, ApiError, type Settings as SettingsData, type TuneType, type TuneTypeInfo } from '../api'
import { longDate, minutesAndSeconds } from '../format'
import { useLoad } from '../useLoad'

/** Days from one ISO date to another. */
function daysBetween(from: string, to: string): number {
  return Math.round((Date.parse(to) - Date.parse(from)) / 86_400_000)
}

/** The ISO date `days` before another. */
function daysBefore(date: string, days: number): string {
  const d = new Date(`${date}T12:00:00`)
  d.setDate(d.getDate() - days)
  return d.toISOString().slice(0, 10)
}

/**
 * Settings (DESIGN.md): the usual session length, one date to be ready for with its name, the usual
 * length of each tune type (what a new tune starts with), and the version. Opened from Progress.
 */
export function Settings({ date, onClose }: { date: string; onClose: () => void }) {
  const loaded = useLoad(() => Promise.all([api.settings(), api.tuneTypes()]), 'settings')
  if (loaded.state === 'loading') {
    return <main className="screen" aria-busy="true" />
  }
  if (loaded.state === 'failed') {
    return (
      <main className="screen">
        <button type="button" className="link-button" onClick={onClose}>Back to Progress</button>
        <p role="alert">{loaded.message}</p>
      </main>
    )
  }
  const [settings, types] = loaded.value
  return <SettingsForm settings={settings} types={types} date={date} onClose={onClose} />
}

function SettingsForm({ settings, types, date, onClose }: {
  settings: SettingsData
  types: TuneTypeInfo[]
  date: string
  onClose: () => void
}) {
  const [usualMinutes, setUsualMinutes] = useState(settings.usualMinutes)
  const [targetName, setTargetName] = useState(settings.targetName ?? '')
  const [targetDate, setTargetDate] = useState(settings.targetDate ?? '')
  const [lengths, setLengths] = useState<Partial<Record<TuneType, number>>>(settings.usualLengths)
  const [problem, setProblem] = useState<string | null>(null)
  const [saved, setSaved] = useState(false)

  const hasDate = targetDate !== ''
  const ready = usualMinutes >= 5 && (hasDate === (targetName.trim() !== ''))

  async function save() {
    try {
      await api.saveSettings({
        usualMinutes,
        targetDate: hasDate ? targetDate : null,
        targetName: hasDate ? targetName.trim() : null,
        usualLengths: lengths,
      })
      setProblem(null)
      setSaved(true)
    } catch (error) {
      setProblem(error instanceof ApiError ? error.message : String(error))
    }
  }

  return (
    <main className="screen">
      <button type="button" className="link-button" onClick={onClose}>Back to Progress</button>
      <h1 className="title">Settings</h1>

      <section className="settings-row" aria-label="Usual session length">
        <label className="field">
          <span className="field-label">Usual session length, in minutes</span>
          <input className="text-input figures length-input" type="number" min={5} max={600} value={usualMinutes}
            onChange={(event) => setUsualMinutes(Number(event.target.value) || 0)} />
        </label>
      </section>

      <section className="settings-row" aria-label="A date to be ready for">
        <h2 className="block-label group-heading">A date to be ready for</h2>
        <label className="field">
          <span className="field-label">Name</span>
          <input className="text-input" type="text" value={targetName} placeholder="Winter competition"
            onChange={(event) => setTargetName(event.target.value)} />
        </label>
        <label className="field">
          <span className="field-label">Date</span>
          <input className="text-input" type="date" value={targetDate} onChange={(event) => setTargetDate(event.target.value)} />
        </label>
        {hasDate && <DateNote date={date} target={targetDate} />}
        {hasDate !== (targetName.trim() !== '') && (
          <p className="secondary">{hasDate ? 'Give the date a name.' : 'Choose the date as well.'}</p>
        )}
        {(hasDate || targetName !== '') && (
          <button type="button" className="link-button" onClick={() => {
            setTargetDate('')
            setTargetName('')
          }}>Remove the date</button>
        )}
      </section>

      <section className="settings-row" aria-label="Usual lengths by type">
        <h2 className="block-label group-heading">Usual lengths by type</h2>
        <p className="secondary">What a new tune starts with. Changing one doesn't change tunes you've already added.</p>
        <ul className="hairline-list">
          {types.filter((type) => type.type !== 'PIOBAIREACHD').map((type) => (
            <li key={type.type} className="tune-row">
              <label className="length-row usual-length">
                <span>{type.name.charAt(0).toUpperCase() + type.name.slice(1)}</span>
                <input className="text-input figures length-input" type="text" inputMode="numeric"
                  aria-label={`Usual length of a ${type.name}`}
                  defaultValue={minutesAndSeconds(lengths[type.type] ?? type.defaultLengthSeconds ?? 0)}
                  onChange={(event) => {
                    const match = /^(\d+):([0-5]\d)$/.exec(event.target.value.trim())
                    if (match) setLengths({ ...lengths, [type.type]: Number(match[1]) * 60 + Number(match[2]) })
                  }} />
              </label>
            </li>
          ))}
          <li className="tune-row secondary">A piobaireachd is short (7:00), medium (12:00) or long (20:00).</li>
        </ul>
      </section>

      <p className="secondary">Version {__APP_VERSION__}</p>
      {problem && <p role="alert">{problem}</p>}
      {saved && <p role="status">Saved.</p>}
      <button type="button" className="primary-button" disabled={!ready} onClick={save}>Save</button>
    </main>
  )
}

/** How far away the date is, when its fortnight begins, and what it covers. */
function DateNote({ date, target }: { date: string; target: string }) {
  const days = daysBetween(date, target)
  const fortnight = daysBefore(target, 13)
  if (days < 0) {
    return <p className="secondary">That date has passed.</p>
  }
  return (
    <p className="secondary">
      {days === 0 ? 'Today.' : `${days} ${days === 1 ? 'day' : 'days'} away.`}{' '}
      {daysBetween(fortnight, date) >= 0 ? `Its fortnight began on ${longDate(fortnight)}.` : `Its fortnight begins on ${longDate(fortnight)}.`}{' '}
      Every tune and fixed set in rotation gets a play in that fortnight.
    </p>
  )
}
