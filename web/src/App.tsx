import { useState } from 'react'
import { ChartBar, List, Moon, Music, Settings as SettingsIcon } from 'lucide-react'
import { api } from './api'
import { today } from './format'
import { FirstRun } from './screens/FirstRun'
import { Plans } from './screens/Plans'
import { Progress } from './screens/Progress'
import { Repertoire } from './screens/Repertoire'
import { Settings } from './screens/Settings'
import { Tonight } from './screens/Tonight'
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
 * The app. A piper with no tunes and no plans yet gets the first run; everyone else the four tabs.
 */
export function App({ date: given }: { date?: string }) {
  // The night is fixed when the app opens, so a session played past midnight stays on the night it
  // began; the next night starts with the next visit.
  const [date] = useState(() => given ?? today())
  const setup = useLoad(() => Promise.all([api.plans(), api.progress(date)]), 'setup')
  const [firstRun, setFirstRun] = useState<'tonight' | 'plans' | null>(null)

  if (setup.state === 'loading') {
    // Opening the app: the loader, large, until the first screen is ready (DESIGN.md).
    return <main className="screen opening"><Loader size={96} /></main>
  }
  const fresh = setup.state === 'ready' && setup.value[0].length === 0 && setup.value[1].tunes.length === 0
  if (fresh && firstRun === null) {
    return <FirstRun onDone={setFirstRun} />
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

  function open(name: TabName) {
    if (name === 'Tonight' && (tab !== 'Tonight' || settings) && readInProgress(date) === null) {
      setVisit(visit + 1)
    }
    setSettings(false)
    setTab(name)
  }
  const showing = (name: TabName) => !settings && tab === name

  return (
    <>
      <div hidden={!showing('Tonight')}><Tonight key={visit} date={date} onFocus={setFocused} /></div>
      {showing('Repertoire') && <Repertoire date={date} />}
      {showing('Plans') && <Plans date={date} buildOwn={buildOwn} />}
      {showing('Progress') && <Progress date={date} />}
      {settings && <Settings date={date} backTo={tab} onClose={() => setSettings(false)} />}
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
