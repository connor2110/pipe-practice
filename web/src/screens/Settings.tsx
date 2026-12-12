import { useState } from 'react'
import { Minus, Plus } from 'lucide-react'
import { friendlyError, api, type PiobaireachdSize, type Settings as SettingsData, type TuneType, type TuneTypeInfo } from '../api'
import { longDate, minutesAndSeconds, titleCase } from '../format'
import { Sheet } from '../Sheet'
import { useLoad } from '../useLoad'
import { useWide } from '../useWide'
import { useInstall } from '../install'
import { AddToHomeScreen } from './Installed'
import { FeedbackAdmin, FeedbackForm } from './Feedback'
import { PipersAdmin } from './PipersAdmin'
import { SharedListsReview } from './SharedLists'
import { TuneNameReview } from './TuneNameReview'
import { readInProgress, sendLeftovers, unsaved } from './tonightInProgress'
import { forgetThePhonesCopy } from '../phonesCopy'
import { Failed, PlaceholderRows } from '../Waiting'
import { DatesList } from './DatesList'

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
 * Settings' tabs (builder note 55; DESIGN.md, "Settings in three tabs"), and a fourth, Admin, for an
 * admin on a wide screen alone (builder note 56).
 */
export type SettingsTab = 'practice' | 'dates' | 'account' | 'admin'

const TABS: [SettingsTab, string][] = [['practice', 'Practice'], ['dates', 'Dates'], ['account', 'Account']]
const WITH_ADMIN: [SettingsTab, string][] = [...TABS, ['admin', 'Admin']]

/**
 * Settings (DESIGN.md): on Practice, the usual session length, the rest, the usual length of each
 * tune type and of a short, medium and long piobaireachd (what a new tune starts with), Advanced
 * and Tune keys; on Dates, the dates to be ready for (DatesList); on Account, the piper's account
 * and the version. Opened from Progress.
 */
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
  // Send Feedback only where the server has it on (builder note 63; BIRL_FEEDBACK).
  const feedback = account.state === 'ready' && account.value?.feedback === true
  if (loaded.state === 'loading') {
    return <main className="screen" aria-busy="true"><h1 className="title main-title">Settings</h1><PlaceholderRows rows={4} /></main>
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
    admin={admin} feedback={feedback} initialTab={initialTab} />
}

function SettingsForm({ settings, types, date, backTo, onClose, admin, feedback, initialTab }: {
  settings: SettingsData
  types: TuneTypeInfo[]
  date: string
  backTo: string
  onClose: () => void
  /** Whether the Admin tab is shown: an admin, on a wide screen. */
  admin: boolean
  /** Whether Send Feedback is on here. */
  feedback: boolean
  initialTab: SettingsTab
}) {
  const [chosen, setTab] = useState<SettingsTab>(initialTab)
  // Send Feedback (builder note 63): its screen open, and the thanks once it's sent.
  const [writing, setWriting] = useState(false)
  const [thanked, setThanked] = useState(false)
  // Admin on a screen narrowed since: Practice, as the tab is gone.
  const tab = !admin && chosen === 'admin' ? 'practice' : chosen
  const [usualMinutes, setUsualMinutes] = useState(settings.usualMinutes)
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

  const sizesInOrder = (sizes.SHORT ?? 0) < (sizes.MEDIUM ?? 0) && (sizes.MEDIUM ?? 0) < (sizes.LONG ?? 0)
  const ready = usualMinutes >= 5 && sizesInOrder && unreadable.size === 0
  // The dates save themselves on the Dates tab (DatesList), so Save leaves them alone.
  const asSaved: SettingsData = {
    usualMinutes,
    targetDate: settings.targetDate,
    targetName: settings.targetName,
    datesSeparately: true,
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

  // Save, and what it says, under the settings it saves: on Practice only (the dates save themselves).
  const saveRow = (
    <>
      {problem && <p role="alert">{problem}</p>}
      {saved && <p role="status">Saved.</p>}
      <button type="button" className="primary-button" disabled={saving || !ready} onClick={save}>
        {saving ? 'Saving…' : 'Save'}
      </button>
    </>
  )

  if (writing) {
    return <FeedbackForm onCancel={() => setWriting(false)} onSent={() => {
      setWriting(false)
      setThanked(true)
      setTab('account')
    }} />
  }

  return (
    // The Admin tab's table and two columns need the width a wide screen has (builder note 56).
    <main className={tab === 'admin' ? 'screen screen-admin' : 'screen'}>
      <button type="button" className="link-button" onClick={onClose}>Back to {backTo}</button>
      <h1 className="title main-title">Settings</h1>
      <Tabs tabs={admin ? WITH_ADMIN : TABS} tab={tab} onTab={setTab} />

      {/* Every tab stays in the page, hidden when it isn't showing, so a change not yet saved on
          Practice (a length half typed, say) is kept while another tab is open (builder note 55). */}
      <div role="tabpanel" id="settings-practice" aria-labelledby="settings-tab-practice" hidden={tab !== 'practice'}>
        <section className="settings-row" aria-label="Usual Session Length">
          <label className="field">
            <span className="field-label">Usual Session Length, in Minutes</span>
            <input className="text-input figures length-input" type="number" min={5} max={600} value={usualMinutes}
              onChange={(event) => setUsualMinutes(Number(event.target.value) || 0)} />
          </label>
        </section>

        <section className="settings-row" aria-label="Rest Between Items">
          <div className="switch-row">
            <span className="block-text">
              <span>Rest Between Items</span>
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

        <section className="settings-row" aria-label="Usual Lengths by Type">
          <h2 className="block-label group-heading">Usual Lengths by Type</h2>
          <p className="secondary">What a new tune starts with. Changing one doesn't change tunes you've already added.</p>
          <ul className="hairline-list">
            {types.filter((type) => type.type !== 'PIOBAIREACHD').map((type) => (
              <li key={type.type} className="tune-row">
                <LengthRow label={titleCase(type.name)}
                  name={`Usual length of a ${type.name}`} seconds={lengths[type.type] ?? type.defaultLengthSeconds ?? 0}
                  onChange={(seconds) => setLengths({ ...lengths, [type.type]: seconds })}
                  onReadable={(ok) => readable(type.type, ok)} />
              </li>
            ))}
            {SIZES.map(([size, word]) => (
              <li key={size} className="tune-row">
                <LengthRow label={`${titleCase(word)} Piobaireachd`}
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
                <span>Tune Keys</span>
                <input type="checkbox" role="switch" checked={tuneKeys} onChange={(event) => setTuneKeys(event.target.checked)} />
              </label>
              <p className="secondary">
                Give each tune its key (A, D, B minor or G). A set of one type, such as two 6/8 marches, then comes in
                different keys where it can. MSRs and hornpipe and jigs are left as they are.
              </p>
            </>
          )}
        </section>

        {saveRow}
      </div>

      <div role="tabpanel" id="settings-dates" aria-labelledby="settings-tab-dates" hidden={tab !== 'dates'}>
        {/* Read when the tab is first opened, and again each time it's opened. */}
        {tab === 'dates' && <DatesList date={date} />}
      </div>

      <div role="tabpanel" id="settings-account" aria-labelledby="settings-tab-account" hidden={tab !== 'account'}>
        {/* Builder note 60: one row per action, its words on the left and one outlined button on the
            right, a hairline between rows; never two buttons side by side. */}
        {thanked && <p role="status">Thanks. Your feedback is sent.</p>}
        <AccountRow date={date} />
        <section className="settings-row" aria-label="Birl">
          <h2 className="block-label group-heading">Birl</h2>
          <ul className="action-rows">
            {/* Builder note 63: words to Connor, read in the Admin tab. */}
            {feedback && (
              <ActionRow title="Send Feedback" detail="Tell Connor what works and what doesn't.">
                <button type="button" className="chip" aria-label="Write Feedback" onClick={() => {
                  setThanked(false)
                  setWriting(true)
                }}>Write</button>
              </ActionRow>
            )}
            <HomeScreen />
            {/* Builder note 59: the list of changes, also reached from Tonight's "New in Birl". */}
            <ActionRow title="What's New" detail="Changes to Birl, newest first.">
              <a className="chip" href="/whats-new" aria-label="See What's New">See</a>
            </ActionRow>
            <ActionRow title={`Version ${__APP_VERSION__}`} />
          </ul>
        </section>
      </div>

      {admin && (
        <div role="tabpanel" id="settings-admin" aria-labelledby="settings-tab-admin" hidden={tab !== 'admin'}>
          {/* Read when the tab is first opened, not with Settings. */}
          {tab === 'admin' && (
            <>
              <PipersAdmin />
              {feedback && <FeedbackAdmin />}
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
      {problem && <p role="alert">{problem}</p>}
      <ul className="action-rows">
        <ActionRow title={name ?? email ?? 'Signed In'}
          detail={`${name ? `${email ?? 'No email'}, with ` : 'With '}${SERVICES[provider ?? ''] ?? 'a service'}`}>
          {!waiting && (
            <button type="button" className="chip" disabled={signingOut} onClick={() => void signOut(false)}>
              {signingOut ? 'Signing Out…' : 'Sign Out'}
            </button>
          )}
        </ActionRow>
        {waiting && (
          <li className="action-confirm" role="group" aria-label="Sign out?">
            <p role="alert">Some practice on this phone hasn't reached Birl yet. Signing out now loses it.</p>
            <div className="outlined-pair">
              <button type="button" className="chip" disabled={signingOut} onClick={() => void signOut(true)}>Sign Out Anyway</button>
              <button type="button" className="chip" onClick={() => setWaiting(false)}>Not Yet</button>
            </div>
          </li>
        )}
        <ActionRow title="Download My Data" detail="Everything Birl keeps, as a file.">
          <a className="chip" href={DOWNLOAD} download aria-label="Download My Data">Download</a>
        </ActionRow>
        <ActionRow title="Privacy Notice" detail="What Birl keeps, why, and what you can do about it.">
          <a className="chip" href="/privacy" aria-label="Read the Privacy Notice">Read</a>
        </ActionRow>
        <ActionRow title="About Birl" detail="What it is, and who it's for.">
          <a className="chip" href="/about?from=app" aria-label="Read About Birl">Read</a>
        </ActionRow>
        <SharedLists />
        <ActionRow title="Delete My Account" detail="Everything, for good.">
          <button type="button" className="chip delete-chip" aria-label="Delete My Account" onClick={() => setDeleting(true)}>
            Delete
          </button>
        </ActionRow>
      </ul>
      {deleting && (
        <Sheet title="Delete your account?" onClose={() => setDeleting(false)}>
          <p>Everything is removed from Birl's servers and from this phone: your tunes, sets, plans and practice log.
            It can't be undone.</p>
          {problem && <p role="alert">{problem}</p>}
          <a className="primary-button" href={DOWNLOAD} download>Download My Data First</a>
          <div className="outlined-pair">
            <button type="button" className="chip" disabled={removing} onClick={() => void deleteAccount()}>
              {removing ? 'Deleting…' : 'Delete Account'}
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
  if (deleted) return <ActionRow title="Shared Tune Lists" detail="Your shared tune lists are deleted." />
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
    <ActionRow title="Shared Tune Lists"
      detail={problem ?? `${count} you've shared to help improve Birl.`}>
      <button type="button" className="chip" onClick={() => void remove()}
        aria-label={`Delete the Tune ${count === 1 ? 'List' : 'Lists'} I've Shared (${count})`}>Delete</button>
    </ActionRow>
  )
}

/**
 * One row of the Account tab (builder note 60; the canvas's SettingsAccount): its words on the
 * left, with a small grey line under where there is one, and at most one outlined button on the
 * right. Rows sit on hairlines, at least 60px tall, so nothing that can be tapped touches.
 */
function ActionRow({ title, detail, children }: { title: string; detail?: string; children?: React.ReactNode }) {
  return (
    <li className="action-row">
      <span className="action-words">
        <span>{title}</span>
        {detail && <span className="secondary action-detail">{detail}</span>}
      </span>
      {children}
    </li>
  )
}

/** Everything kept for the piper, as a file (the API names it birl-data-<day>.json). */
const DOWNLOAD = '/api/account/data'

/** The install prompt stays here after "Not now" (DESIGN.md), as a row; nothing once Birl is installed. */
function HomeScreen() {
  const install = useInstall()
  if (install.way === null) return null
  return (
    <li className="action-row" aria-label="Home screen">
      <AddToHomeScreen asRow />
    </li>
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
export function DateNote({ date, target }: { date: string; target: string }) {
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
