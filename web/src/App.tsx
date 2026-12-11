import { useEffect, useState } from 'react'
import { ChartBar, List, Moon, Music, Settings as SettingsIcon } from 'lucide-react'
import { api, ApiError, type Account, SIGNED_OUT_EVENT, type TonightAsk } from './api'
import { ownedBy } from './phonesCopy'
import { today } from './format'
import { FirstRun } from './screens/FirstRun'
import { Landing } from './screens/Landing'
import { SignIn } from './screens/SignIn'
import { Plans } from './screens/Plans'
import { Progress } from './screens/Progress'
import { Repertoire } from './screens/Repertoire'
import { Settings } from './screens/Settings'
import { Tonight } from './screens/Tonight'
import { Assistant } from './screens/Assistant'
import { readInProgress } from './screens/tonightInProgress'
import { useLoad } from './useLoad'
import { useWide } from './useWide'
import { Loader } from './Waiting'

const TABS = [
  { name: 'Tonight', Icon: Moon },
  { name: 'Repertoire', Icon: Music },
  { name: 'Plans', Icon: List },
  { name: 'Progress', Icon: ChartBar },
] as const

type TabName = (typeof TABS)[number]['name']

/**
 * What the phone last knew (DESIGN.md: once signed in, the app works offline; only the first
 * sign-in needs a connection): "signed-in", or "signed-out" on a server that asks for sign-in.
 * Nothing kept means the server didn't ask, or hasn't been reached yet.
 */
const SIGN_IN = 'birl.signIn'

function lastKnown(): string | null {
  try {
    return localStorage.getItem(SIGN_IN)
  } catch {
    return null
  }
}

function keep(state: 'signed-in' | 'signed-out' | null) {
  try {
    if (state === null) localStorage.removeItem(SIGN_IN)
    else localStorage.setItem(SIGN_IN, state)
  } catch {
    // Storage off: the app still works; offline it just can't tell.
  }
}

/** What a server from before sign-in is: no sign-in, as before accounts. */
const NO_SIGN_IN: Account = { signInRequired: false, providers: [], signedIn: true, provider: null, email: null, name: null }

/**
 * The app. With sign-in on (release 3), a piper not signed in gets the sign-in screen first, and
 * again if the server ever says their session has gone. With it off, the app is as before.
 */
export function App({ date }: { date?: string }) {
  const [attempt, setAttempt] = useState(0)
  // A server from before sign-in has no /account (404): that's sign-in off, not "can't reach Birl".
  const account = useLoad(() => api.account().catch((error: unknown) =>
    error instanceof ApiError && error.status === 404 ? Promise.resolve(NO_SIGN_IN) : Promise.reject(error)), `account-${attempt}`)
  useEffect(() => {
    // The server says no one is signed in (a session that has gone): ask again who is, so the
    // sign-in screen shows what the server offers. Offline, the phone now knows to ask for sign-in.
    const onSignedOut = () => {
      keep('signed-out')
      setAttempt((tries) => tries + 1)
    }
    window.addEventListener(SIGNED_OUT_EVENT, onSignedOut)
    return () => window.removeEventListener(SIGNED_OUT_EVENT, onSignedOut)
  }, [])

  if (account.state === 'loading') {
    return <main className="screen opening"><Loader size={96} /></main>
  }
  if (account.state === 'failed') {
    // Can't reach Birl: a piper who has signed in carries on with what the phone keeps; one who
    // hasn't is told signing in needs a connection.
    if (lastKnown() === 'signed-out') {
      return <SignIn providers={[]} offline onRetry={() => setAttempt(attempt + 1)} />
    }
    return <Practice date={date} />
  }
  const { signInRequired, signedIn, providers, id } = account.value
  const needed = signInRequired === true && !signedIn
  // What the phone keeps is this account's: another's, left by a session that ran out, goes first.
  // Keyed on the account's number, which never changes and is never shared (an email can be both).
  if (signInRequired === true && signedIn && typeof id === 'number') ownedBy(String(id))
  keep(signInRequired === true ? (needed ? 'signed-out' : 'signed-in') : null)
  if (needed) {
    // Signed out, "/" is the landing page with sign-in on it (DESIGN.md, Connor, 10 Dec 2026). The
    // sign-in screen comes back when there's something to say: sign-in failed, or the email
    // already has an account through the other service.
    return new URLSearchParams(window.location.search).has('sign-in')
      ? <SignIn providers={providers} /> : <Landing providers={providers} />
  }
  return <Practice date={date} />
}

/**
 * Practice: a piper with no tunes and no plans yet gets the first run; everyone else the four tabs.
 */
function Practice({ date: given }: { date?: string }) {
  // The night is fixed when the app opens, so a session played past midnight stays on the night it
  // began; the next night starts with the next visit.
  const [date] = useState(() => given ?? today())
  const setup = useLoad(() => Promise.all([api.plans(), api.progress(date)]), 'setup')
  const [firstRun, setFirstRun] = useState<'tonight' | 'plans' | null>(null)

  if (setup.state === 'loading') {
    // Opening the app: the loader, large, until the first screen is ready (DESIGN.md).
    return <main className="screen opening"><Loader size={96} /></main>
  }
  const noPlans = setup.state === 'ready' && setup.value[0].length === 0
  const fresh = noPlans && setup.value[1].tunes.length === 0
  if (noPlans && firstRun === null) {
    // No tunes: the first run from the start. Tunes but no plan: from choosing a plan, as Tonight
    // can't be worked out without one (builder note 48).
    return <FirstRun onDone={setFirstRun} fromPlans={!fresh} />
  }
  return <Tabs date={date} first={firstRun === 'plans' ? 'Plans' : 'Tonight'} buildOwn={firstRun === 'plans'} />
}

/**
 * The four tabs along the bottom, each a line icon above its word. On a wide screen (DESIGN.md,
 * "Wide screens") they're a left sidebar, with the app's name above and Settings at the bottom.
 */
function Tabs({ date, first, buildOwn }: { date: string; first: TabName; buildOwn: boolean }) {
  const [tab, setTab] = useState<TabName>(first)
  const wide = useWide()
  // Settings, opened from the sidebar (on a phone it opens from Progress).
  const [settings, setSettings] = useState(false)
  // While playing, and at the end of a session, the tabs stay out of the way.
  const [focused, setFocused] = useState(false)
  // Tonight stays mounted while another tab is open, so a session under way isn't lost. With none
  // under way, coming back to it loads it afresh, with any tunes or plans changed meanwhile.
  const [visit, setVisit] = useState(0)
  // A length and plan the piper asked the assistant for: Tonight opens with them, once.
  const [asked, setAsked] = useState<TonightAsk | null>(null)

  /** Opens Tonight as the assistant proposed; not while a session is under way there. */
  function openTonight(ask: TonightAsk): boolean {
    if (readInProgress(date) !== null) return false
    setAsked(ask)
    setVisit((v) => v + 1)
    setSettings(false)
    setTab('Tonight')
    return true
  }
  // The assistant saved or undid something: the screens load afresh (Tonight only with no
  // session under way, as when coming back to it).
  const [changes, setChanges] = useState(0)
  // Counted from the latest value, not this render's: two saves at once ("Save both plans") each
  // reload the screens.
  function changed() {
    setChanges((n) => n + 1)
    if (readInProgress(date) === null) setVisit((v) => v + 1)
  }

  function open(name: TabName) {
    if (name === 'Tonight' && (tab !== 'Tonight' || settings) && readInProgress(date) === null) {
      setAsked(null)
      setVisit(visit + 1)
    }
    setSettings(false)
    setTab(name)
  }
  const showing = (name: TabName) => !settings && tab === name

  return (
    <>
      <div hidden={!showing('Tonight')}><Tonight key={visit} date={date} onFocus={setFocused} asked={asked} /></div>
      {showing('Repertoire') && <Repertoire key={changes} date={date} />}
      {showing('Plans') && <Plans key={changes} date={date} buildOwn={buildOwn} />}
      {showing('Progress') && <Progress key={changes} date={date} />}
      {settings && <Settings date={date} backTo={tab} onClose={() => setSettings(false)} />}
      <Assistant shown={!focused && !settings} onChanged={changed}
        tonight={{ canOpen: () => readInProgress(date) === null, open: openTonight }} />
      <nav className="tabs" aria-label="Screens" hidden={focused}>
        {wide && <span className="sidebar-name">Birl</span>}
        {TABS.map(({ name, Icon }) => (
          <button key={name} type="button" className="tab" aria-current={showing(name) ? 'page' : undefined}
            onClick={() => open(name)}>
            <Icon size={24} strokeWidth={1.75} aria-hidden="true" />
            {name}
          </button>
        ))}
        {wide && (
          <button type="button" className="tab sidebar-settings" aria-current={settings ? 'page' : undefined}
            onClick={() => setSettings(true)}>
            <SettingsIcon size={24} strokeWidth={1.75} aria-hidden="true" />
            Settings
          </button>
        )}
      </nav>
    </>
  )
}
