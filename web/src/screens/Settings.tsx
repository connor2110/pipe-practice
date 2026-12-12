import { useState } from 'react'
import { Minus, Plus } from 'lucide-react'
import { friendlyError, api, type PiobaireachdSize, type Settings as SettingsData, type TuneType, type TuneTypeInfo } from '../api'
import { longDate, minutesAndSeconds } from '../format'
import { Sheet } from '../Sheet'
import { useLoad } from '../useLoad'
import { useWide } from '../useWide'
import { useInstall } from '../install'
import { AddToHomeScreen } from './Installed'
import { PipersAdmin } from './PipersAdmin'
import { SharedListsReview } from './SharedLists'
import { TuneNameReview } from './TuneNameReview'
import { readInProgress, sendLeftovers, unsaved } from './tonightInProgress'
import { forgetThePhonesCopy } from '../phonesCopy'
import { Failed, PlaceholderRows } from '../Waiting'

// Dates here are calendar days with no time of day, so the arithmetic is all in UTC: a local time
// read back as UTC can land on the next or previous day, far enough east or west.

/** Days from one ISO date to another. */
export function daysBetween(from: string, to: string): number {
  return Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86_400_000)
}

/** The ISO date `days` before another. */
export function daysBefore(date: string, days: number): string {
  const d = new Date(`${date}T00:00:00Z`)
  d.setUTCDate(d.getUTCDate() - days)
  return d.toISOString().slice(0, 10)
}

/**
 * Settings (DESIGN.md): the usual session length, one date to be ready for with its name, the usual
 * length of each tune type and of a short, medium and long piobaireachd (what a new tune starts
 * with), and the version. Opened from Progress.
 */
/**
 * Settings' tabs (builder note 55; DESIGN.md, "Settings in three tabs"), and a fourth, Admin, for an
 * admin on a wide screen alone (builder note 56).
 */
export type SettingsTab = 'practice' | 'dates' | 'account' | 'admin'

const TABS: [SettingsTab, string][] = [['practice', 'Practice'], ['dates', 'Dates'], ['account', 'Account']]
const WITH_ADMIN: [SettingsTab, string][] = [...TABS, ['admin', 'Admin']]

export function Settings({ date, backTo = 'Progress', onClose, initialTab = 'practice' }: {
  date: string
  /** The screen "Back" returns to: Progress, where a phone opens Settings, or the sidebar's last. */
  backTo?: string
  onClose: () => void
  /** The tab it opens on: Practice, unless (as Tonight's date block will) asked for Dates. */
  initialTab?: SettingsTab
}) {
  const loaded = useLoad(() => Promise.all([api.settings(), api.tuneTypes()]), 'settings')
  // The Admin tab (builder note 56): for an admin, and only in the wide layout, where the side bar
  // replaces the bottom bar; on a phone an admin sees the three tabs like anyone. Unknown, no tab.
  // Hiding it isn't the check: the server checks the admin on every admin endpoint.
  const account = useLoad(() => api.account().catch(() => null), 'settings-admin')
  const wide = useWide()
  const admin = wide && account.state === 'ready' && account.value?.admin === true
  if (loaded.state === 'loading') {
    return <main className="screen" aria-busy="true"><h1 className="title">Settings</h1><PlaceholderRows rows={4} /></main>
  }
  if (loaded.state === 'failed') {
    return (
      <main className="screen">
        <button type="button" className="link-button" onClick={onClose}>Back to {backTo}</button>
        <Failed message={loaded.message} retry={loaded.retry} />
      </main>
    )
  }
  const [settings, types] = loaded.value
  return <SettingsForm settings={settings} types={types} date={date} backTo={backTo} onClose={onClose}
    admin={admin} initialTab={initialTab} />
}

function SettingsForm({ settings, types, date, backTo, onClose, admin, initialTab }: {
  settings: SettingsData
  types: TuneTypeInfo[]
  date: string
  backTo: string
  onClose: () => void
  /** Whether the Admin tab is shown: an admin, on a wide screen. */
  admin: boolean
  initialTab: SettingsTab
}) {
  const [chosen, setTab] = useState<SettingsTab>(initialTab)
  // Admin on a screen narrowed since: Practice, as the tab is gone.
  const tab = !admin && chosen === 'admin' ? 'practice' : chosen
  const [usualMinutes, setUsualMinutes] = useState(settings.usualMinutes)
  const [targetName, setTargetName] = useState(settings.targetName ?? '')
  const [targetDate, setTargetDate] = useState(settings.targetDate ?? '')
  const [lengths, setLengths] = useState<Partial<Record<TuneType, number>>>(settings.usualLengths)
  const [sizes, setSizes] = useState<Partial<Record<PiobaireachdSize, number>>>(settings.piobaireachdLengths)
  const [problem, setProblem] = useState<string | null>(null)
  // The settings as last saved: "Saved." shows only while the form still says the same.
  const [savedAs, setSavedAs] = useState<string | null>(null)
  const [advanced, setAdvanced] = useState(settings.advanced ?? false)
  const [tuneKeys, setTuneKeys] = useState(settings.tuneKeys ?? false)
  const [restSeconds, setRestSeconds] = useState(settings.restSeconds ?? 120)
  // The version saves are made from: each save's answer gives the next (builder note 50), so saving
  // twice from this screen works, and a save after another device's is refused.
  const [version, setVersion] = useState(settings.version)
  // Length fields whose text isn't m:ss yet: Save waits for them.
  const [unreadable, setUnreadable] = useState<ReadonlySet<string>>(new Set())

  const hasDate = targetDate !== ''
  const sizesInOrder = (sizes.SHORT ?? 0) < (sizes.MEDIUM ?? 0) && (sizes.MEDIUM ?? 0) < (sizes.LONG ?? 0)
  const ready = usualMinutes >= 5 && (hasDate === (targetName.trim() !== '')) && sizesInOrder && unreadable.size === 0
  const asSaved: SettingsData = {
    usualMinutes,
    targetDate: hasDate ? targetDate : null,
    targetName: hasDate ? targetName.trim() : null,
    usualLengths: lengths,
    piobaireachdLengths: sizes,
    advanced,
    tuneKeys,
    restSeconds,
  }
  const saved = savedAs === JSON.stringify(asSaved)

  function readable(field: string, ok: boolean) {
    setUnreadable((now) => {
      const next = new Set(now)
      if (ok) next.delete(field)
      else next.add(field)
      return next
    })
  }

  // While a save is on its way: "Saving…", and it can't be pressed twice (DESIGN.md).
  const [saving, setSaving] = useState(false)

  async function save() {
    if (saving) return
    setSaving(true)
    try {
      const answer = await api.saveSettings(asSaved, version)
      setVersion(answer.version)
      setProblem(null)
      setSavedAs(JSON.stringify(asSaved))
    } catch (error) {
      setProblem(friendlyError(error))
    } finally {
      setSaving(false)
    }
  }

  // What holds Save back on each tab. One Save covers both tabs' settings, so when it waits for
  // something on the tab that isn't showing, the Save row says what and where (drone, #157).
  const datesWait = hasDate === (targetName.trim() !== '') ? null
    : hasDate ? 'Save waits for the Dates tab: the date needs a name.' : 'Save waits for the Dates tab: the date needs a day.'
  const practiceWait = usualMinutes < 5 ? 'Save waits for the Practice tab: the usual session is at least 5 minutes.'
    : !sizesInOrder ? 'Save waits for the Practice tab: the piobaireachd lengths are out of order.'
      : unreadable.size > 0 ? "Save waits for the Practice tab: a length isn't minutes and seconds yet." : null
  const elsewhere = tab === 'practice' ? datesWait : tab === 'dates' ? practiceWait : null

  // Save, and what it says, under the settings it saves: on Practice, and on Dates while the one date
  // is still saved with the rest (until the dates of builder note 54 save themselves). Saving from
  // either saves both.
  const saveRow = (
    <>
      {problem && <p role="alert">{problem}</p>}
      {saved && <p role="status">Saved.</p>}
      {elsewhere && <p className="secondary">{elsewhere}</p>}
      <button type="button" className="primary-button" disabled={saving || !ready} onClick={save}>
        {saving ? 'Saving…' : 'Save'}
      </button>
    </>
  )

  return (
    // The Admin tab's table and two columns need the width a wide screen has (builder note 56).
    <main className={tab === 'admin' ? 'screen screen-admin' : 'screen'}>
      <button type="button" className="link-button" onClick={onClose}>Back to {backTo}</button>
      <h1 className="title">Settings</h1>
      <Tabs tabs={admin ? WITH_ADMIN : TABS} tab={tab} onTab={setTab} />

      {/* Every tab stays in the page, hidden when it isn't showing, so a change not yet saved on
          Practice (a length half typed, say) is kept while another tab is open (builder note 55). */}
      <div role="tabpanel" id="settings-practice" aria-labelledby="settings-tab-practice" hidden={tab !== 'practice'}>
        <section className="settings-row" aria-label="Usual session length">
          <label className="field">
            <span className="field-label">Usual session length, in minutes</span>
            <input className="text-input figures length-input" type="number" min={5} max={600} value={usualMinutes}
              onChange={(event) => setUsualMinutes(Number(event.target.value) || 0)} />
          </label>
        </section>

        <section className="settings-row" aria-label="Rest between items">
          <div className="switch-row">
            <span className="block-text">
              <span>Rest between items</span>
              <span className="secondary block-detail">Between every two items of a session. It counts towards the time.</span>
            </span>
            <span className="stepper">
              <button type="button" className="chip" aria-label="Half a minute less rest" disabled={restSeconds <= 0}
                onClick={() => setRestSeconds(Math.max(0, restSeconds - 30))}><Minus size={18} aria-hidden="true" /></button>
              <span className="figures stepper-value rest-value">{restSeconds === 0 ? 'Off' : minutesAndSeconds(restSeconds)}</span>
              <button type="button" className="chip" aria-label="Half a minute more rest" disabled={restSeconds >= 600}
                onClick={() => setRestSeconds(Math.min(600, restSeconds + 30))}><Plus size={18} aria-hidden="true" /></button>
            </span>
          </div>
        </section>

        <section className="settings-row" aria-label="Usual lengths by type">
          <h2 className="block-label group-heading">Usual lengths by type</h2>
          <p className="secondary">What a new tune starts with. Changing one doesn't change tunes you've already added.</p>
          <ul className="hairline-list">
            {types.filter((type) => type.type !== 'PIOBAIREACHD').map((type) => (
              <li key={type.type} className="tune-row">
                <LengthRow label={type.name.charAt(0).toUpperCase() + type.name.slice(1)}
                  name={`Usual length of a ${type.name}`} seconds={lengths[type.type] ?? type.defaultLengthSeconds ?? 0}
                  onChange={(seconds) => setLengths({ ...lengths, [type.type]: seconds })}
                  onReadable={(ok) => readable(type.type, ok)} />
              </li>
            ))}
            {SIZES.map(([size, word]) => (
              <li key={size} className="tune-row">
                <LengthRow label={`${word.charAt(0).toUpperCase() + word.slice(1)} piobaireachd`}
                  name={`Usual length of a ${word} piobaireachd`} seconds={sizes[size] ?? 0}
                  onChange={(seconds) => setSizes({ ...sizes, [size]: seconds })}
                  onReadable={(ok) => readable(size, ok)} />
              </li>
            ))}
          </ul>
          {!sizesInOrder && <p className="secondary">A short piobaireachd must be shorter than a medium one, and a medium one shorter than a long one.</p>}
        </section>

        <section className="settings-row" aria-label="Advanced">
          <label className="field switch-row">
            <span>Advanced</span>
            <input type="checkbox" role="switch" checked={advanced} onChange={(event) => setAdvanced(event.target.checked)} />
          </label>
          <p className="secondary">
            Focus tunes: mark a tune you're polishing and it comes up about twice as often as the rest of its type.
            Timed blocks: a warm-up or technique in a plan, with a countdown.
          </p>
          {advanced && (
            <>
              <label className="field switch-row">
                <span>Tune keys</span>
                <input type="checkbox" role="switch" checked={tuneKeys} onChange={(event) => setTuneKeys(event.target.checked)} />
              </label>
              <p className="secondary">
                Give each tune its key (A, D, B minor or G). A set of one type, such as two 6/8 marches, then comes in
                different keys where it can. MSRs and hornpipe and jigs are left as they are.
              </p>
            </>
          )}
        </section>

        {tab === 'practice' && saveRow}
      </div>

      <div role="tabpanel" id="settings-dates" aria-labelledby="settings-tab-dates" hidden={tab !== 'dates'}>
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

        {tab === 'dates' && saveRow}
      </div>

      <div role="tabpanel" id="settings-account" aria-labelledby="settings-tab-account" hidden={tab !== 'account'}>
        <AccountRow date={date} />
        <HomeScreen />
        {/* Builder note 59: the list of changes, also reached from Tonight's "New in Birl". */}
        <section className="settings-row" aria-label="What's new">
          <a className="link-button" href="/whats-new">What's new</a>
          <p className="secondary">Changes to Birl, newest first.</p>
        </section>
        <p className="secondary">Version {__APP_VERSION__}</p>
      </div>

      {admin && (
        <div role="tabpanel" id="settings-admin" aria-labelledby="settings-tab-admin" hidden={tab !== 'admin'}>
          {/* Read when the tab is first opened, not with Settings. */}
          {tab === 'admin' && (
            <>
              <PipersAdmin />
              <div className="admin-columns">
                <TuneNameReview />
                <SharedListsReview />
              </div>
            </>
          )}
        </div>
      )}
    </main>
  )
}

/**
 * The tab row under Settings' title: three words with a line under the one showing, not the
 * bottom bar's icons. A screen reader hears tabs; the arrow keys, Home and End move between them.
 */
function Tabs({ tabs, tab, onTab }: {
  tabs: [SettingsTab, string][]
  tab: SettingsTab
  onTab: (tab: SettingsTab) => void
}) {
  function key(event: React.KeyboardEvent, index: number) {
    const to = event.key === 'ArrowRight' ? (index + 1) % tabs.length
      : event.key === 'ArrowLeft' ? (index + tabs.length - 1) % tabs.length
        : event.key === 'Home' ? 0 : event.key === 'End' ? tabs.length - 1 : null
    if (to === null) return
    event.preventDefault()
    const next = tabs[to]?.[0] ?? 'practice'
    onTab(next)
    document.getElementById(`settings-tab-${next}`)?.focus()
  }
  return (
    <div className="settings-tabs" role="tablist" aria-label="Settings">
      {tabs.map(([name, word], index) => (
        <button key={name} type="button" role="tab" id={`settings-tab-${name}`} aria-controls={`settings-${name}`}
          aria-selected={tab === name} tabIndex={tab === name ? 0 : -1} className="settings-tab"
          onClick={() => onTab(name)} onKeyDown={(event) => key(event, index)}>
          {word}
        </button>
      ))}
    </div>
  )
}

const SERVICES: Record<string, string> = { GOOGLE: 'Google', APPLE: 'Apple' }

/**
 * The piper's account, in Settings (DESIGN.md, "Account, in Settings"): who they're signed in as,
 * with which service, and Sign out, which clears what the phone keeps and returns to the sign-in
 * screen. Nothing is lost by it (DESIGN.md): earlier nights still waiting are sent first, and if
 * anything on the phone still hasn't reached Birl (offline, or tonight's last ticks), it says so
 * and the piper chooses. Then "Download my data" (a JSON file of everything kept), and "Delete my
 * account": a sheet like deleting a tune, whose first offer is the download. Nothing with sign-in off.
 */
function AccountRow({ date }: { date: string }) {
  const account = useLoad(() => api.account(), 'settings-account')
  const [problem, setProblem] = useState<string | null>(null)
  const [signingOut, setSigningOut] = useState(false)
  const [waiting, setWaiting] = useState(false)
  // "Delete my account": the sheet open, then the deletion under way.
  const [deleting, setDeleting] = useState(false)
  const [removing, setRemoving] = useState(false)
  if (account.state !== 'ready' || !account.value.signInRequired || !account.value.signedIn) return null
  const { provider, email, name } = account.value

  async function signOut(anyway: boolean) {
    setSigningOut(true)
    setProblem(null)
    try {
      if (!anyway) {
        const left = await sendLeftovers(date)
        const tonight = readInProgress(date)
        if (left.length > 0 || (tonight !== null && unsaved(tonight))) {
          setWaiting(true)
          setSigningOut(false)
          return
        }
      }
      await api.signOut()
      forgetThePhonesCopy()
      window.location.assign('/')
    } catch (error) {
      setProblem(friendlyError(error))
      setSigningOut(false)
    }
  }

  async function deleteAccount() {
    setRemoving(true)
    setProblem(null)
    try {
      await api.deleteAccount()
      forgetThePhonesCopy()
      window.location.assign('/')
    } catch (error) {
      setProblem(friendlyError(error))
      setRemoving(false)
    }
  }

  return (
    <section className="settings-row" aria-label="Account">
      <h2 className="block-label group-heading">Account</h2>
      <p>
        {name && <>{name}<br /></>}
        <span className="secondary">{email ?? 'No email'}, with {SERVICES[provider ?? ''] ?? 'a service'}</span>
      </p>
      {problem && <p role="alert">{problem}</p>}
      {waiting ? (
        <div role="group" aria-label="Sign out?">
          <p role="alert">Some practice on this phone hasn't reached Birl yet. Signing out now loses it.</p>
          <div className="outlined-pair">
            <button type="button" className="chip" disabled={signingOut} onClick={() => void signOut(true)}>Sign out anyway</button>
            <button type="button" className="chip" onClick={() => setWaiting(false)}>Not yet</button>
          </div>
        </div>
      ) : (
        <button type="button" className="chip" disabled={signingOut} onClick={() => void signOut(false)}>
          {signingOut ? 'Signing out…' : 'Sign out'}
        </button>
      )}
      <a className="link-button" href={DOWNLOAD} download>Download my data</a>
      <a className="link-button" href="/privacy">Privacy notice</a>
      <a className="link-button" href="/about?from=app">About Birl</a>
      <SharedLists />
      <button type="button" className="link-button delete-link" onClick={() => setDeleting(true)}>Delete my account</button>
      {deleting && (
        <Sheet title="Delete your account?" onClose={() => setDeleting(false)}>
          <p>Everything is removed from Birl's servers and from this phone: your tunes, sets, plans and practice log.
            It can't be undone.</p>
          {problem && <p role="alert">{problem}</p>}
          <a className="primary-button" href={DOWNLOAD} download>Download my data first</a>
          <div className="outlined-pair">
            <button type="button" className="chip" disabled={removing} onClick={() => void deleteAccount()}>
              {removing ? 'Deleting…' : 'Delete account'}
            </button>
            <button type="button" className="chip" onClick={() => setDeleting(false)}>Cancel</button>
          </div>
        </Sheet>
      )}
    </section>
  )
}

/**
 * The tune lists the piper shared to help improve Birl (Connor, 8 Dec 2026): a link to delete them
 * all, shown only while there are some. Withdrawing is as easy as the tick that shared them.
 */
function SharedLists() {
  const status = useLoad(() => api.assistant().catch(() => null), 'settings-shared-lists')
  const [deleted, setDeleted] = useState(false)
  const [problem, setProblem] = useState<string | null>(null)
  if (deleted) return <p className="secondary">Your shared tune lists are deleted.</p>
  const count = status.state === 'ready' ? status.value?.sharedLists ?? 0 : 0
  if (count === 0) return null

  async function remove() {
    setProblem(null)
    try {
      await api.deleteSharedLists()
      setDeleted(true)
    } catch (error) {
      setProblem(friendlyError(error))
    }
  }

  return (
    <>
      <button type="button" className="link-button" onClick={() => void remove()}>
        Delete the tune {count === 1 ? 'list' : 'lists'} I've shared ({count})
      </button>
      {problem && <p role="alert">{problem}</p>}
    </>
  )
}

/** Everything kept for the piper, as a file (the API names it birl-data-<day>.json). */
const DOWNLOAD = '/api/account/data'

/** The install prompt stays here after "Not now" (DESIGN.md); nothing once Birl is installed. */
function HomeScreen() {
  const install = useInstall()
  if (install.way === null) return null
  return (
    <section className="settings-row" aria-label="Home screen">
      <AddToHomeScreen />
    </section>
  )
}

const SIZES: [PiobaireachdSize, string][] = [['SHORT', 'short'], ['MEDIUM', 'medium'], ['LONG', 'long']]

/**
 * One usual length, typed as minutes and seconds ("1:05"). A change counts once it reads as m:ss;
 * until then the row says how to write it, and `onReadable(false)` holds Save back.
 */
function LengthRow({ label, name, seconds, onChange, onReadable }: {
  label: string
  name: string
  seconds: number
  onChange: (seconds: number) => void
  onReadable: (ok: boolean) => void
}) {
  const [bad, setBad] = useState(false)
  return (
    <>
      <label className="length-row usual-length">
        <span>{label}</span>
        <input className="text-input figures length-input" type="text" inputMode="numeric" aria-label={name}
          defaultValue={minutesAndSeconds(seconds)}
          onChange={(event) => {
            const match = /^(\d+):([0-5]\d)$/.exec(event.target.value.trim())
            setBad(match === null)
            onReadable(match !== null)
            if (match) onChange(Number(match[1]) * 60 + Number(match[2]))
          }} />
      </label>
      {bad && <p className="secondary">Type it as minutes and seconds, like 1:05.</p>}
    </>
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
